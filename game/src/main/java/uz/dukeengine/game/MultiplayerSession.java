package uz.dukeengine.game;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import uz.dukeengine.core.network.HostTransport;
import uz.dukeengine.core.network.LockstepGate;
import uz.dukeengine.core.network.LockstepScheduler;
import uz.dukeengine.core.network.RelayFallback;
import uz.dukeengine.core.network.SocketTransport;
import uz.dukeengine.core.network.Transport;

/**
 * A LAN game of two or more players over TCP: one machine hosts, the rest join.
 *
 * <p>Classic RTS networking — no world state ever crosses the wire, only each
 * player's commands, applied by every deterministic simulation at the same frame
 * numbers. Guests connect only to the host, which passes every message on to
 * everyone else; see {@link HostTransport} for why that ordering matters.
 *
 * <p>This class owns the lobby handshake and the wiring to {@link DukeGame}; the
 * lock-step rules themselves live in {@link LockstepGate}.
 *
 * <p>The handshake runs on the raw socket, before lock-step messages start
 * flowing on it:
 * <pre>
 * guest → host   DUKE-JOIN &lt;the port it listens on, should it have to relay&gt;
 * host  → guest  DUKE-WELCOME &lt;yourIndex&gt; &lt;playerCount&gt; &lt;scenario, "=" and URL-encoded, or "-"&gt;
 * host  → guest  DUKE-PEERS &lt;index=address:port …&gt;   (once everyone has arrived)
 * host  → guest  DUKE-START
 * </pre>
 * All machines must be running the same game definition.
 *
 * <p><b>The host leaving is not the end.</b> Every guest listens from the start, and the host tells each where the
 * others listen: the fallback order is the players by seat, agreed before the first frame. When the host's link drops,
 * the next living player in that order takes over relaying and the others reconnect to it ({@code DUKE-REJOIN
 * &lt;index&gt;}, answered {@code DUKE-RELAYING}) — the reference's packet router fallback; see {@link LockstepGate}
 * for how no frame is lost or doubled on the way. Whoever cannot be reached has left, as each machine sees it: one cut
 * off from everybody plays on alone, as in the reference.
 */
public final class MultiplayerSession implements AutoCloseable {

    public static final int DEFAULT_PORT = 7777;

    /** The host is always the first player; guests are numbered after it. */
    public static final int HOST_PLAYER_INDEX = 1;

    /** Input latency in logic frames (3 = 100ms at 30Hz) that hides network lag. */
    static final int FRAME_DELAY = 3;

    private static final java.util.logging.Logger LOG =
            java.util.logging.Logger.getLogger(MultiplayerSession.class.getName());

    /** How long a connection may take to say its first line, over a channel the game opened. */
    static final int HELLO_MILLIS = 5000;

    /** How long the peers look for one another after the relay has gone before the game is over. */
    private static final int REJOIN_MILLIS = 5000;

    private final Transport transport;
    private final LockstepGate gate;
    private final int localPlayerIndex;
    private final int playerCount;
    /** Where each guest listens, should it have to relay: the fallback order is their seats. */
    private final Map<Integer, InetSocketAddress> listeners;
    /** Where this machine listens, should it have to relay; null for the host, which already does. */
    private final ServerSocket listening;
    /** The ways to the game it has found since the first, closed with it. */
    private final List<Transport> later = new CopyOnWriteArrayList<>();
    private String scenarioSpec = "";

    private MultiplayerSession(Transport transport, int localPlayerIndex, int playerCount, boolean host,
            Map<Integer, InetSocketAddress> listeners, ServerSocket listening) {
        this.transport = transport;
        this.localPlayerIndex = localPlayerIndex;
        this.playerCount = playerCount;
        this.listeners = Map.copyOf(listeners);
        this.listening = listening;
        var scheduler = new LockstepScheduler(
                IntStream.rangeClosed(1, playerCount).boxed().toList());
        scheduler.init();
        this.gate = new LockstepGate(scheduler, transport, localPlayerIndex, FRAME_DELAY, host, this::reconnect);
    }

    /**
     * The game found again without {@code gone}: this machine takes over relaying if it is the next in the seats'
     * order, or reconnects to whichever of the players before it answers first.
     */
    private RelayFallback.Relay reconnect(int gone, SortedSet<Integer> stillIn) {
        for (int next : stillIn) {
            if (next == localPlayerIndex) {
                return listening == null ? null : relayFor(stillIn);
            }
            var address = listeners.get(next);
            var socket = address == null ? null : connect(address);
            if (socket == null) {
                continue; // gone too, or never listening: the next in the order
            }
            try {
                write(socket, "DUKE-REJOIN " + localPlayerIndex);
                // Answered only by a machine that is relaying: one whose own relay is still there never accepts, and
                // a machine cut off alone must not wait on it for good.
                socket.setSoTimeout(REJOIN_MILLIS);
                var answer = readLine(socket);
                socket.setSoTimeout(0);
                if (answer == null || !answer.startsWith("DUKE-RELAYING")) {
                    closeQuietly(socket);
                    continue;
                }
                var way = SocketTransport.wrap(socket, wire(), next);
                later.add(way);
                return new RelayFallback.Relay(way, false, Set.of());
            } catch (IOException e) {
                closeQuietly(socket);
            }
        }
        return null;
    }

    /** This machine the relay now: every other player still in, taken on as it reconnects, for a while. */
    private RelayFallback.Relay relayFor(SortedSet<Integer> stillIn) {
        var relay = HostTransport.takingResends(wire());
        later.add(relay);
        var reached = new TreeSet<Integer>();
        long until = millisNow() + REJOIN_MILLIS;
        while (reached.size() < stillIn.size() - 1 && millisNow() < until) {
            try {
                listening.setSoTimeout((int) Math.max(1, until - millisNow()));
                var socket = listening.accept();
                socket.setSoTimeout(REJOIN_MILLIS);
                var hello = readLine(socket);
                socket.setSoTimeout(0);
                int index = hello == null || !hello.startsWith("DUKE-REJOIN") ? -1
                        : Integer.parseInt(hello.trim().split("\\s+")[1]);
                if (!stillIn.contains(index) || index == localPlayerIndex || reached.contains(index)) {
                    closeQuietly(socket);
                    continue;
                }
                write(socket, "DUKE-RELAYING");
                relay.addGuest(index, socket);
                reached.add(index);
            } catch (IOException | RuntimeException e) {
                // timed out, or a stranger: whoever has not come by now is gone too
            }
        }
        return new RelayFallback.Relay(relay, true, reached);
    }

    /** A connection to where a player listens, tried for a while; null where nobody answers. */
    private static Socket connect(InetSocketAddress address) {
        long until = millisNow() + REJOIN_MILLIS;
        while (millisNow() < until) {
            var socket = new Socket();
            try {
                socket.connect(address, 1000);
                return socket;
            } catch (IOException notYet) {
                closeQuietly(socket);
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
        }
        return null;
    }

    /**
     * Host a game and wait for {@code playerCount - 1} guests.
     *
     * <p>Guests are welcomed as they arrive but nobody starts until everyone is
     * present, so no peer is left stalling on a player who has not connected yet.
     *
     * @param onGuestJoined told how many are in so far, for a lobby to display
     */
    public static MultiplayerSession host(ServerSocket server, int playerCount,
            String scenarioSpec, IntConsumer onGuestJoined) throws IOException {
        return host(server, playerCount, scenarioSpec, onGuestJoined, java.time.Duration.ZERO);
    }

    /**
     * The same, each guest's first line awaited no longer than {@code limit}: one that connects and never says {@code
     * DUKE-JOIN} is let go and its seat kept for the next to come, holding up nobody. {@code Duration.ZERO} is none.
     */
    public static MultiplayerSession host(ServerSocket server, int playerCount, String scenarioSpec,
            IntConsumer onGuestJoined, java.time.Duration limit) throws IOException {
        if (playerCount < 2) {
            throw new IllegalArgumentException("a network game needs at least two players");
        }
        var spec = scenarioSpec == null ? "" : scenarioSpec;
        int millis = millis(limit);
        Map<Integer, Socket> guests = new LinkedHashMap<>();
        Map<Integer, InetSocketAddress> listening = new LinkedHashMap<>();
        try {
            int index = HOST_PLAYER_INDEX + 1;
            while (index <= playerCount) {
                var socket = server.accept();
                try {
                    socket.setSoTimeout(millis);
                    var hello = readLine(socket);
                    socket.setSoTimeout(0);
                    if (hello == null || !hello.startsWith("DUKE-JOIN")) {
                        throw new IOException("not a guest's hello: " + hello);
                    }
                    var said = hello.trim().split("\\s+");
                    if (said.length > 1) {
                        listening.put(index, new InetSocketAddress(socket.getInetAddress(),
                                Integer.parseInt(said[1])));
                    }
                    write(socket, welcome(index, playerCount, spec));
                } catch (IOException | RuntimeException stranger) {
                    // Silent, a stranger, or gone at once: let go, its seat kept for the next to come — the guests
                    // already seated are not one connection's to send home.
                    LOG.info(() -> "let go of a connection from " + socket.getRemoteSocketAddress() + ": " + stranger);
                    listening.remove(index);
                    closeQuietly(socket);
                    continue;
                }
                guests.put(index, socket);
                if (onGuestJoined != null) {
                    onGuestJoined.accept(guests.size());
                }
                index++;
            }
            var peers = new StringBuilder("DUKE-PEERS");
            listening.forEach((seat, where) -> peers.append(' ').append(seat).append('=')
                    .append(where.getAddress().getHostAddress()).append(':').append(where.getPort()));
            for (var socket : guests.values()) {
                write(socket, peers.toString());
                write(socket, "DUKE-START");
            }
        } catch (IOException | RuntimeException e) {
            for (var socket : guests.values()) {
                closeQuietly(socket);
            }
            throw e;
        }

        var transport = new HostTransport(wire());
        for (var guest : guests.entrySet()) {
            transport.addGuest(guest.getKey(), guest.getValue());
        }
        var session = new MultiplayerSession(transport, HOST_PLAYER_INDEX, playerCount, true, listening, null);
        session.scenarioSpec = spec;
        return session;
    }

    /**
     * Where a host takes its guests from over channels of lines the game opens itself — a WebSocket through an HTTPS
     * gateway, one per guest as each connects: the next one, waiting for it.
     */
    @FunctionalInterface
    public interface Guests {
        uz.dukeengine.core.network.LineChannel next() throws IOException;
    }

    /**
     * Host a game over channels of lines the game supplies, one per guest, and wait for {@code playerCount - 1} of
     * them: the handshake and everything after it as over sockets, line for line. A guest reached this way listens on
     * no port, so should the host leave, nobody can take over relaying for it.
     */
    public static MultiplayerSession host(Guests guests, int playerCount, String scenarioSpec,
            IntConsumer onGuestJoined) throws IOException {
        if (playerCount < 2) {
            throw new IllegalArgumentException("a network game needs at least two players");
        }
        var spec = scenarioSpec == null ? "" : scenarioSpec;
        Map<Integer, uz.dukeengine.core.network.LineChannel> joined = new LinkedHashMap<>();
        try {
            for (int index = HOST_PLAYER_INDEX + 1; index <= playerCount; index++) {
                uz.dukeengine.core.network.LineChannel channel;
                try {
                    channel = guests.next();
                } catch (java.util.NoSuchElementException none) {
                    throw new IOException("no guest left to take", none); // a list of them, used up
                }
                var hello = helloOf(channel);
                if (hello == null || !hello.startsWith("DUKE-JOIN")) {
                    LOG.info(() -> "let go of a channel that said " + hello);
                    channel.close(); // its seat kept for the next to come
                    index--;
                    continue;
                }
                channel.send(welcome(index, playerCount, spec));
                joined.put(index, channel);
                if (onGuestJoined != null) {
                    onGuestJoined.accept(joined.size());
                }
            }
            for (var channel : joined.values()) {
                channel.send("DUKE-PEERS"); // no guest of a channel listens anywhere
                channel.send("DUKE-START");
            }
        } catch (IOException | RuntimeException e) {
            joined.values().forEach(uz.dukeengine.core.network.LineChannel::close);
            throw e;
        }
        var transport = new HostTransport(wire());
        joined.forEach(transport::addGuest);
        var session = new MultiplayerSession(transport, HOST_PLAYER_INDEX, playerCount, true, Map.of(), null);
        session.scenarioSpec = spec;
        return session;
    }

    /**
     * Join a hosted game over a channel of lines the game opened itself — a WebSocket through the host's gateway — and
     * wait until the host starts it: the handshake and everything after it as over a socket, line for line.
     */
    public static MultiplayerSession join(uz.dukeengine.core.network.LineChannel channel) throws IOException {
        String welcome;
        try {
            if (!channel.send("DUKE-JOIN")) {
                throw new IOException("the channel to the host is closed");
            }
            welcome = channel.receive();
            if (welcome == null || !welcome.startsWith("DUKE-WELCOME")) {
                throw new IOException("host refused: " + welcome);
            }
            var go = channel.receive(); // until every other guest has arrived
            if (go != null && go.startsWith("DUKE-PEERS")) {
                go = channel.receive();
            }
            if (go == null || !go.startsWith("DUKE-START")) {
                throw new IOException("host closed the lobby: " + go);
            }
        } catch (IOException | RuntimeException e) {
            channel.close();
            throw e;
        }
        var parts = welcome.trim().split("\\s+");
        var session = new MultiplayerSession(SocketTransport.over(channel, wire(), HOST_PLAYER_INDEX),
                Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), false, Map.of(), null);
        session.scenarioSpec = specOf(parts);
        return session;
    }

    /**
     * The first line on {@code channel}, or null where none came within {@link #HELLO_MILLIS} — the channel closed
     * then, so one connection that says nothing holds up neither the lobby nor whoever closes it.
     */
    static String helloOf(uz.dukeengine.core.network.LineChannel channel) {
        var answer = new java.util.concurrent.atomic.AtomicInteger(); // 0 waiting, 1 answered, 2 too late
        java.util.concurrent.CompletableFuture.delayedExecutor(HELLO_MILLIS, java.util.concurrent.TimeUnit.MILLISECONDS)
                .execute(() -> {
                    if (answer.compareAndSet(0, 2)) {
                        channel.close();
                    }
                });
        var hello = channel.receive();
        return answer.compareAndSet(0, 1) ? hello : null;
    }

    /** The host's welcome to the guest in seat {@code index}: its seat, the players, and the settings encoded. */
    static String welcome(int index, int playerCount, String spec) {
        return "DUKE-WELCOME " + index + " " + playerCount + " "
                + (spec.isEmpty() ? "-" : "=" + java.net.URLEncoder.encode(spec, StandardCharsets.UTF_8));
    }

    /** The settings a welcome carries, decoded: sent encoded, so a spec with spaces in it is one word of the line. */
    private static String specOf(String[] welcome) {
        return welcome.length > 3 && welcome[3].startsWith("=")
                ? java.net.URLDecoder.decode(welcome[3].substring(1), StandardCharsets.UTF_8) : "";
    }

    /** Join a hosted game at {@code host:port}. Blocks until the host starts it. */
    public static MultiplayerSession join(String host, int port) throws IOException {
        return join(host, port, java.time.Duration.ZERO);
    }

    /**
     * The same, the connection and each line of the handshake awaited no longer than {@code limit} — the welcome at
     * once, the start once every other guest has arrived — or an {@link IOException}: a host that took the connection
     * and then said nothing, hung or gone without the connection being reset, held the join for good. A lobby that
     * waits long for its players gives a limit to match; {@code Duration.ZERO} is none.
     */
    public static MultiplayerSession join(String host, int port, java.time.Duration limit) throws IOException {
        return join(host, port, limit, 0);
    }

    /**
     * The same, listening on {@code listenPort} should it have to relay — 0 for any the machine gives it, a different
     * one each game: a firewall that lets a game in by port, as a player opens one for a LAN game, can be told this
     * one, as the reference uses one fixed port for all its traffic (8088).
     */
    public static MultiplayerSession join(String host, int port, java.time.Duration limit, int listenPort)
            throws IOException {
        int millis = millis(limit);
        var listening = new ServerSocket(listenPort); // should it ever have to relay
        var socket = new Socket();
        String welcome;
        String go;
        Map<Integer, InetSocketAddress> peers = new LinkedHashMap<>();
        try {
            socket.connect(new InetSocketAddress(host, port), millis);
            socket.setSoTimeout(millis);
            write(socket, "DUKE-JOIN " + listening.getLocalPort());
            welcome = readLine(socket);
            if (welcome == null || !welcome.startsWith("DUKE-WELCOME")) {
                throw new IOException("host refused: " + welcome);
            }
            go = readLine(socket); // until every other guest has arrived
            if (go != null && go.startsWith("DUKE-PEERS")) {
                for (var one : go.trim().split("\\s+")) {
                    int equals = one.indexOf('=');
                    int colon = one.lastIndexOf(':');
                    if (equals > 0 && colon > equals) {
                        peers.put(Integer.parseInt(one.substring(0, equals)), new InetSocketAddress(
                                one.substring(equals + 1, colon), Integer.parseInt(one.substring(colon + 1))));
                    }
                }
                go = readLine(socket);
            }
            if (go == null || !go.startsWith("DUKE-START")) {
                throw new IOException("host closed the lobby: " + go);
            }
            socket.setSoTimeout(0); // lock-step reads wait as long as a peer takes
        } catch (IOException e) {
            closeQuietly(socket);
            listening.close();
            throw e instanceof java.net.SocketTimeoutException
                    ? new IOException("the host said nothing for " + millis + " ms", e) : e;
        }
        var parts = welcome.trim().split("\\s+");
        int assigned = Integer.parseInt(parts[1]);
        int playerCount = Integer.parseInt(parts[2]);

        var session = new MultiplayerSession(
                SocketTransport.wrap(socket, wire(), HOST_PLAYER_INDEX),
                assigned, playerCount, false, peers, listening);
        session.scenarioSpec = specOf(parts); // "=" is never an encoding's
        return session;
    }

    /**
     * The host's settings for the match, exactly as the host gave them — spaces, line breaks and all: the choice
     * {@link DukeGame} makes of a map and factions, or whatever a game that runs its own lobby writes of its slots.
     */
    public String getScenarioSpec() {
        return scenarioSpec;
    }

    /** The engine player index this machine controls. */
    public int getLocalPlayerIndex() {
        return localPlayerIndex;
    }

    /** How many players the game started with. */
    public int getPlayerCount() {
        return playerCount;
    }

    /** True once this machine can no longer reach the game (for a guest: the host is gone). */
    public boolean isConnectionLost() {
        return gate.isConnectionLost();
    }

    /**
     * Whether the game can still advance, and if not, why — a peer waiting on a
     * slow player looks exactly like one whose game has ended.
     */
    public uz.dukeengine.core.network.SessionState getState() {
        return gate.getState();
    }

    /** True once the worlds have diverged and the game has been stopped. */
    public boolean isDesynced() {
        return gate.getState() == uz.dukeengine.core.network.SessionState.DESYNCED;
    }

    /** Told, by player index, how far another machine has got loading the match. */
    public void onPeerProgress(java.util.function.BiConsumer<Integer, Integer> listener) {
        gate.onPeerProgress(listener);
    }

    /**
     * Say how far this machine has got loading the match, and take in what the others have said — on the thread
     * doing the load, until the match starts stepping.
     */
    public void shareProgress(int percent) {
        gate.shareProgress(percent);
        gate.pumpWhileLoading();
    }

    /** Take in what the others have said, saying nothing new. */
    void listenWhileLoading() {
        gate.pumpWhileLoading();
    }

    /** Told every line said to this machine's player, its own included. */
    void onChat(java.util.function.Consumer<uz.dukeengine.core.network.ChatLine> listener) {
        gate.onChat(listener);
    }

    /** Say a line to these players and take in what has arrived — on the game's own thread. */
    void say(String text, java.util.Collection<Integer> to) {
        gate.say(text, to);
    }

    /** Take in what has arrived between frames — on the game's own thread. */
    void listen() {
        gate.pumpBetweenFrames();
    }

    /**
     * Whom the game is waiting for while it does not move, and how long since each was last heard from — for a waiting
     * screen, the reference's, which it shows once the frame has not moved for 5 s. Empty while the game moves.
     */
    public List<uz.dukeengine.core.network.LockstepGate.Waiting> waitingFor() {
        return gate.waitingFor();
    }

    /**
     * On the host: take out a player who has sent nothing for {@code limit} while the game waits on him, his silence
     * filled in and his leaving told from a frame nobody has run, the same on every machine — as one whose link closed
     * is. On a guest: let go of a host that has sent nothing for twice that while the game waits, once it has been
     * heard step, as if its link closed — the game found again through the next in the seats, or over. Through a
     * relay that holds no seat, set its own limit too ({@link MultiplayerRelay#setSilenceLimit}). The reference's is 60 s; {@code
     * Duration.ZERO}, the default, waits for ever.
     */
    public void setSilenceLimit(java.time.Duration limit) {
        gate.setSilenceLimit(limit == null ? 0L : limit.toMillis());
    }

    /**
     * On the host alone: take out a player who has sent nothing for {@code limit} while the game waits on him, as
     * {@link #setSilenceLimit} does — without touching how long a guest waits on a silent host.
     */
    public void setPlayerSilenceLimit(java.time.Duration limit) {
        gate.setPlayerSilenceLimit(limit == null ? 0L : limit.toMillis());
    }

    /**
     * On a guest alone: let go of a host that has sent nothing for {@code limit} while the game waits, once it has
     * been heard step, as {@link #setSilenceLimit} does at twice its limit. Keep it above the host's own limit for
     * the players it waits on. {@code Duration.ZERO}, the default, waits for ever.
     */
    public void setRelaySilenceLimit(java.time.Duration limit) {
        gate.setRelaySilenceLimit(limit == null ? 0L : limit.toMillis());
    }

    /** On the host: take {@code player} out on the game's word — a vote on its waiting screen — the same way. */
    public void takeOut(int player) {
        gate.takeOut(player);
    }

    /** Told, by player index, when a player drops out of the game. */
    public void onPlayerLeft(IntConsumer listener) {
        gate.onPlayerLeft(listener);
    }

    /**
     * Told once, on the game's thread, when the host has closed the game on purpose ({@link #closeRoom}): over at
     * once — the game is not found again through the next in the seats, and the silence limit is not waited out.
     */
    public void onRoomClosed(Runnable listener) {
        gate.onRoomClosed(listener);
    }

    /**
     * On the host: say to every guest that the game is closed on purpose, then close — what a host leaving the game
     * does, so its guests end at once with {@link #onRoomClosed} and not as a lost connection. From any thread; on a
     * guest it only closes.
     */
    public void closeRoom() {
        gate.closeRoom();
        close();
    }

    /** Told once, when this machine is cut off from the game for good. */
    public void onConnectionLost(Runnable listener) {
        gate.onConnectionLost(listener);
    }

    /** Told once, the first time this machine's world disagrees with another's. */
    public void onDesync(java.util.function.Consumer<uz.dukeengine.core.network.Desync> listener) {
        gate.onDesync(listener);
    }

    /** The first disagreement found, or {@code null} while every peer still agrees. */
    public uz.dukeengine.core.network.Desync getDesync() {
        return gate.getDesync();
    }

    /**
     * Say a line of the game's own to every other player, beside the lock-step, from any thread: a file on its way,
     * that must not hold up the frames. Over the first relay only: when the host goes, it goes with it.
     */
    public void aside(String text) {
        transport.aside(localPlayerIndex, text);
    }

    /** Told, on a reader's thread and never the game's, each line another player said aside: who, and what. */
    public void onAside(java.util.function.BiConsumer<Integer, String> listener) {
        transport.onAside(listener);
    }

    /** Buffer a local command, one the kind of game's wire carries: it ships with the next frame submission. */
    void issueLocal(uz.dukeengine.core.message.Command command) {
        gate.issueLocal(command);
    }

    /**
     * The wire the players' commands travel on: that of the kind of game on the classpath ({@code Flavour.found}),
     * which the match it carries runs on too.
     */
    private static uz.dukeengine.core.network.PacketCodec wire() {
        return uz.dukeengine.core.Flavour.found().codec();
    }

    /**
     * The lock-step gate, called by the engine before every logic step.
     *
     * @return true if the frame may step; false to stall (waiting on a peer)
     */
    boolean beforeStep(uz.dukeengine.core.GameLogic logic) {
        return gate.beforeStep(logic);
    }

    /** Milliseconds from a clock that only goes forward, for how long to look for the others. */
    private static long millisNow() {
        return System.nanoTime() / 1_000_000L;
    }

    /** A limit as a socket's timeout: none for zero. */
    private static int millis(java.time.Duration limit) {
        return limit == null ? 0 : (int) Math.clamp(limit.toMillis(), 0L, Integer.MAX_VALUE);
    }

    private static void write(Socket socket, String line) throws IOException {
        var out = socket.getOutputStream();
        out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
        out.flush(); // the stream is not closed: it goes on to carry lock-step messages
    }

    /**
     * Read one handshake line without reading a byte more.
     *
     * <p>A buffered reader would happily pull the first lock-step messages in
     * along with the handshake and then be thrown away, taking them with it. The
     * connection outlives the handshake, so the handshake must not touch anything
     * that is not addressed to it.
     */
    private static String readLine(Socket socket) throws IOException {
        var in = socket.getInputStream();
        var line = new StringBuilder();
        for (int b = in.read(); b != -1 && b != '\n'; b = in.read()) {
            if (line.length() == uz.dukeengine.core.network.LineChannel.MAX_LINE) {
                throw new IOException("a handshake line longer than " + line.length() + " from "
                        + socket.getRemoteSocketAddress());
            }
            if (b != '\r') {
                line.append((char) b);
            }
        }
        return line.isEmpty() ? null : line.toString();
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException _) {
            // best-effort
        }
    }

    @Override
    public void close() {
        var ways = new ArrayList<Transport>(later);
        ways.add(transport);
        for (var way : ways) {
            if (way instanceof AutoCloseable closeable) {
                try {
                    closeable.close();
                } catch (Exception _) {
                    // best-effort
                }
            }
        }
        if (listening != null) {
            try {
                listening.close();
            } catch (IOException _) {
                // best-effort
            }
        }
    }
}
