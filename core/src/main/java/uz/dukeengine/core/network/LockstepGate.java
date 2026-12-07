package uz.dukeengine.core.network;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.logging.Logger;
import uz.dukeengine.core.GameLogic;
import uz.dukeengine.core.message.Command;

/**
 * The gate a networked engine asks before every logic frame: <em>may this frame
 * run, and if so, what did everyone do on it?</em>
 *
 * <p>Each peer sends its commands {@link #getFrameDelay()} frames ahead of when
 * they execute, so there is time for them to arrive. A frame runs only once every
 * player still in the game has reported for it; otherwise the simulation
 * <b>stalls</b> rather than guessing. Every peer runs the same deterministic
 * simulation over the same commands at the same frame numbers, so their worlds
 * stay bit-identical — checkable with {@link GameLogic#checksum()}.
 *
 * <p>Stalling is the whole trick, and it is also the danger: a player who
 * vanishes would stall everyone forever. So a disconnection must become a fact
 * that every peer applies at the same frame, not something each notices for
 * itself. Only the host may declare it: it fills in the missing player's silence
 * up to a frame nobody has simulated yet, then announces {@link PeerLeft} from
 * that frame on. Guests never decide; they obey.
 *
 * <p>All of that rests on determinism actually holding, which nothing else
 * verifies. So every {@link #CHECKSUM_INTERVAL} frames the peers hash their
 * worlds and say the number out loud ({@link FrameChecksum}). A mismatch
 * <b>ends the game</b>: the {@link SessionState} goes to
 * {@link SessionState#DESYNCED}, this gate never opens again, and the host tells
 * everyone else with a {@link SessionHalted} so no one is left playing on alone.
 * Nothing is repaired — the peers are computing different worlds, and every frame
 * after that is a player deciding about a game only they can see. Stopping where
 * it broke, and saying so, is the honest end.
 *
 * <p><b>The relay leaving is not the end</b> for a peer given a {@link RelayFallback}: the next living player in the
 * order agreed at the start takes over relaying, the others reconnect to it, and every peer sends it everything it
 * held for the frames still in play — its own packets and those it had from others, the old relay's among them —
 * before saying {@link Resent}. Only then does the new relay decide the old one is gone, and from which frame, so a
 * frame some peer ran with the old relay's packet is run with it by all, and none is run twice or skipped. The game
 * stalls while it is found again, as it does for a slow peer.
 *
 * <p>Who left is told as the frame they left from runs, on every peer alike, so what a game does about it — hand their
 * side to an ally, or take it away — happens on the same frame everywhere.
 *
 * <p><b>A peer that goes quiet</b>, its connection still open — a machine hung, asleep, or off its network without the
 * connection being reset — stalls every other for good unless someone decides. While a frame waits, the gate says whom
 * it waits for and how long since each was heard from ({@link #waitingFor}), for a game to draw its waiting screen; the
 * relay takes out a player silent past the limit the game sets ({@link #setSilenceLimit}), or on the game's word, a
 * vote ({@link #takeOut}), exactly as it takes out one whose link closed — the reference's {@code DisconnectManager}.
 * A player taken out is told so and stops.
 */
public final class LockstepGate {

    private static final Logger LOG = Logger.getLogger(LockstepGate.class.getName());

    private final LockstepScheduler scheduler;
    private Transport transport;
    private final int localPlayer;
    private final int frameDelay;
    private boolean host;
    /** Where to find the game again when the relay is gone; null for a peer that stops instead. */
    private final RelayFallback fallback;
    /** Finding the game again, off the game's thread; null while not. */
    private java.util.concurrent.CompletableFuture<RelayFallback.Relay> migrating;
    /** The relay whose loss it is finding the game again after. */
    private int lostRelay;
    /** For a new relay: the peers that reached it and have not yet sent everything they held. */
    private final java.util.Set<Integer> awaitingResent = new java.util.TreeSet<>();
    /** For a new relay: who is gone — the old relay, and those that never reached it — once every resend is in. */
    private final List<Integer> goneOnceResent = new ArrayList<>();
    /** Every packet held for the frames in play and the last few run, by frame and then player: what a resend sends. */
    private final java.util.TreeMap<Integer, Map<Integer, CommandPacket>> history = new java.util.TreeMap<>();
    /** The highest frame each player's packets have been seen for, by anyone it has heard from. */
    private final Map<Integer, Integer> highestHeld = new HashMap<>();
    /** Who leaves from which frame, told as that frame runs. */
    private final java.util.TreeMap<Integer, List<Integer>> leaving = new java.util.TreeMap<>();
    /** The frame about to run. */
    private int nextFrame;
    /**
     * This machine's milliseconds, from a clock that only goes forward: a wall clock set back or on would take out
     * everyone at once, or nobody for an hour. What a waiting screen shows, and who is silent — never the game.
     */
    private final java.util.function.LongSupplier clock;
    /** When each player was last heard from, on {@link #clock}. */
    private final Map<Integer, Long> lastHeard = new HashMap<>();
    private final long startedAt;
    /** When a packet last came from anyone else: for a guest, whether its relay is still there. */
    private long othersHeardAt;
    /** For a guest: whether its relay has been heard step — sent a frame's packet — through the transport it has now. */
    private boolean relayStepped;
    /** For a guest: whether it has let go of the relay it has now. */
    private boolean relayDropped;
    /** How long a player may say nothing while a frame waits on him before the relay takes him out; 0 for ever. */
    private long silenceLimitMillis;
    /** How long a relay may say nothing while a frame waits before a guest lets go of it; 0 for ever. */
    private long relayLimitMillis;
    /** Those the relay has declared gone, each once. */
    private final java.util.Set<Integer> declaredGone = new java.util.HashSet<>();
    /** Those the game has voted out, taken out by the relay at its next frame. */
    private final java.util.concurrent.ConcurrentLinkedQueue<Integer> votedOut =
            new java.util.concurrent.ConcurrentLinkedQueue<>();
    private volatile List<Waiting> waiting = List.of();

    /** A player a frame waits on, and how long since anything was heard from him. */
    public record Waiting(int player, long silentMillis) {
    }

    /**
     * How many frame delays ahead of this peer a packet may be: a peer runs a frame only with everyone's packet for it,
     * so none is more than a delay ahead of another, nor sends more than a delay past its own frame — two, and room.
     */
    private static final int MOST_AHEAD = 4;

    /** How many run frames' packets are kept to resend: no peer is more than a frame delay or two behind another. */
    private static final int HISTORY_FRAMES = 64;

    /**
     * How often the peers compare worlds, in frames. Once a second at 30Hz: a few
     * bytes per player, and a divergence is named within a second of happening —
     * close enough to the cause to be worth investigating.
     */
    public static final int CHECKSUM_INTERVAL = 30;

    /** Enough history to outlive the frames still in flight, and no more. */
    private static final int CHECKSUM_HISTORY = CHECKSUM_INTERVAL * 4;

    private final List<Command> pending = new ArrayList<>();
    private final List<IntConsumer> leftListeners = new ArrayList<>();
    private final List<Runnable> lostConnectionListeners = new ArrayList<>();
    private final List<Runnable> closedListeners = new ArrayList<>();
    private final List<Consumer<Desync>> desyncListeners = new ArrayList<>();
    private final List<Integer> lostLinks = new ArrayList<>(); // filled during pump, on the game thread
    private final List<java.util.function.BiConsumer<Integer, Integer>> progressListeners = new ArrayList<>();
    private final List<Consumer<ChatLine>> chatListeners = new ArrayList<>();

    /** This peer's own view of the world at each checked frame. */
    private final Map<Integer, Long> ownChecksums = new HashMap<>();

    /** Others' views, held until this peer reaches the frame and can compare. */
    private final Map<Integer, Map<Integer, Long>> reportedChecksums = new HashMap<>();

    private int nextSubmitFrame;
    private int lastCheckedFrame = -1;
    private boolean primed;
    private SessionState state = SessionState.RUNNING;
    private Desync desync;

    /**
     * @param localPlayer which player's input this peer supplies
     * @param frameDelay  how many frames ahead commands are sent; the input
     *                    latency players feel, and the lag the game can absorb
     * @param host        whether this peer is the one that decides who is still in
     */
    public LockstepGate(LockstepScheduler scheduler, Transport transport,
            int localPlayer, int frameDelay, boolean host) {
        this(scheduler, transport, localPlayer, frameDelay, host, null);
    }

    /**
     * The same, finding the game again through {@code fallback} when the relay it talks through is gone, rather than
     * stopping — see {@link RelayFallback}.
     */
    public LockstepGate(LockstepScheduler scheduler, Transport transport,
            int localPlayer, int frameDelay, boolean host, RelayFallback fallback) {
        this(scheduler, transport, localPlayer, frameDelay, host, fallback, () -> System.nanoTime() / 1_000_000L);
    }

    LockstepGate(LockstepScheduler scheduler, Transport transport, int localPlayer, int frameDelay, boolean host,
            RelayFallback fallback, java.util.function.LongSupplier clock) {
        if (frameDelay < 1) {
            throw new IllegalArgumentException("frameDelay must be >= 1");
        }
        this.scheduler = scheduler;
        this.transport = transport;
        this.localPlayer = localPlayer;
        this.frameDelay = frameDelay;
        this.host = host;
        this.fallback = fallback;
        this.clock = clock;
        this.startedAt = clock.getAsLong();
        this.othersHeardAt = startedAt;
        this.nextSubmitFrame = frameDelay;

        transport.subscribe(this::receive);
        transport.onLinkLost(lostLinks::add);
    }

    public int getFrameDelay() {
        return frameDelay;
    }

    public int getLocalPlayer() {
        return localPlayer;
    }

    /**
     * Whether the game can still advance, and if not, why.
     *
     * <p>Every reason to stop looks the same from outside — the simulation is
     * simply not moving — so this is what tells a waiting peer apart from a
     * broken one.
     */
    public SessionState getState() {
        return state;
    }

    /**
     * True once this peer can no longer reach the game — for a guest, that the
     * host has gone. Nothing can advance after this; the game should say so
     * rather than sit there frozen.
     */
    public boolean isConnectionLost() {
        return state == SessionState.DISCONNECTED;
    }

    /** Told every line said to this peer, its own included, in the order each sender said them. */
    public void onChat(Consumer<ChatLine> listener) {
        chatListeners.add(listener);
    }

    /** Say a line — from this peer, whoever the game says sent it being this peer's player. */
    public void say(String text, java.util.Collection<Integer> to) {
        transport.send(new ChatLine(localPlayer, List.copyOf(to), text));
    }

    /**
     * Take in what has arrived, between frames as well as before them — what the players say goes on while the
     * game is paused or waiting for a peer. On the game's own thread, like every pump.
     */
    public void pumpBetweenFrames() {
        transport.pump();
    }

    /** Told, by player index, how far another peer has got loading the match — see {@link LoadProgress}. */
    public void onPeerProgress(java.util.function.BiConsumer<Integer, Integer> listener) {
        progressListeners.add(listener);
    }

    /** Say how far this peer has got loading the match, to every other. */
    public void shareProgress(int percent) {
        transport.send(new LoadProgress(localPlayer, percent));
    }

    /**
     * Take in what has arrived before the game has begun to step — the others' progress, and the first commands of
     * any that began first — on the thread doing the loading, which is the only one touching the gate until the
     * simulation's own thread is started.
     */
    public void pumpWhileLoading() {
        transport.pump();
    }

    /** Told, by player index, when a player has been dropped from the game. */
    public void onPlayerLeft(IntConsumer listener) {
        leftListeners.add(listener);
    }

    /**
     * Told once, when this peer is cut off for good.
     *
     * <p>Worth saying out loud: from the outside, a peer that has lost the game
     * and a peer that is merely waiting for a slow player look exactly the same —
     * both are stopped. Silence would leave a player staring at a frozen screen.
     */
    public void onConnectionLost(Runnable listener) {
        lostConnectionListeners.add(listener);
    }

    /**
     * Told once, when the relay has closed the game on purpose ({@link RoomClosed}): over at once, no relay to find
     * again, and not a connection lost. On the game's thread, as every pump.
     */
    public void onRoomClosed(Runnable listener) {
        closedListeners.add(listener);
    }

    /**
     * For the relay: tell every other peer the game is closed on purpose, before its links are let go. From any
     * thread; nothing from a peer that does not relay.
     */
    public void closeRoom() {
        if (host) {
            transport.closeRoom(localPlayer);
        }
    }

    /**
     * Told, once, the first time this peer's world disagrees with another's.
     *
     * <p>Once is deliberate: divergence compounds, so after the first mismatch
     * every later frame differs too and repeating it says nothing new. The first
     * report carries the frame that matters.
     */
    public void onDesync(Consumer<Desync> listener) {
        desyncListeners.add(listener);
    }

    /** The first disagreement found, or {@code null} while the peers still agree. */
    public Desync getDesync() {
        return desync;
    }

    /**
     * Whom the frame about to run is waiting for, and how long since each was last heard from — empty while the game
     * moves. From any thread.
     */
    public List<Waiting> waitingFor() {
        return waiting;
    }

    /**
     * Both limits at once, the relay's {@link #setPlayerSilenceLimit} at {@code millis} and a guest's {@link
     * #setRelaySilenceLimit} at twice it, so a relay waiting on someone else's silence takes him out first and is
     * heard again. A relay that holds no seat ({@code MultiplayerRelay}) keeps a limit of its own: set it there too
     * wherever its players set one, or a guest lets go of a relay that is only waiting on someone else. 0, the
     * default, waits for ever.
     */
    public void setSilenceLimit(long millis) {
        setPlayerSilenceLimit(millis);
        setRelaySilenceLimit(2 * Math.max(0L, millis));
    }

    /**
     * For the relay: take out a player who has sent nothing for {@code millis} while a frame waits on him, as one whose
     * link closed is — the reference's NetworkPlayerTimeoutTime, 60 s. A packet of his, or load progress, is his being
     * heard. 0, the default, waits for ever.
     */
    public void setPlayerSilenceLimit(long millis) {
        this.silenceLimitMillis = Math.max(0L, millis);
    }

    /**
     * For a guest: let go of a relay that has sent nothing for {@code millis} while a frame waits, once it has been
     * heard step, as one whose link closed — so keep it above the relay's own {@link #setPlayerSilenceLimit}, which
     * takes out the one it is waiting on and is heard again. 0, the default, waits for ever.
     */
    public void setRelaySilenceLimit(long millis) {
        this.relayLimitMillis = Math.max(0L, millis);
    }

    /**
     * For the relay: take {@code player} out at its next frame, on the game's word — the reference's vote on its
     * waiting screen — as one whose link closed is. From any thread; a guest's word takes nobody out.
     */
    public void takeOut(int player) {
        votedOut.add(player);
    }

    /** Queue a command from local input; it ships with the next submission. */
    public void issueLocal(Command command) {
        pending.add(command);
    }

    /**
     * Advance the network side of one frame and decide whether the simulation may
     * step. When it may, that frame's commands — everyone's, in a deterministic
     * order — have already been handed to {@code logic}.
     *
     * @return false to stall: someone's input for this frame has not arrived
     */
    public boolean beforeStep(GameLogic logic) {
        if (!state.canAdvance()) {
            // Stopped for good. Nothing more is sent either: a peer that has left
            // the game should not keep talking as though it were still in it.
            return false;
        }
        if (!primed) {
            // Nobody has any input yet, but the first frames still need everyone's
            // "nothing from me" before they can run — from the frame the world is at, which a loaded save puts
            // past 0.
            int from = logic.getFrame();
            for (int frame = from; frame < from + frameDelay; frame++) {
                transport.send(new CommandPacket(frame, localPlayer, List.of()));
            }
            nextSubmitFrame = Math.max(nextSubmitFrame, from + frameDelay);
            primed = true; // after its own echoes: until now this peer did not know which frame its world is at
        }

        int frame = logic.getFrame();
        nextFrame = frame;
        if (migrating != null) {
            if (!migrating.isDone()) {
                return false; // finding the game again: it waits, as for a slow peer
            }
            var relay = migrating.join();
            migrating = null;
            if (relay == null) {
                disconnect();
                return false;
            }
            moveTo(relay);
        }
        transport.pump(); // arrivals and disconnections, in order, on this thread
        handleLostLinks(frame);
        if (migrating != null) {
            return false; // its relay has just gone
        }
        retireOnceAllHaveResent(frame);
        submitLocal(frame);
        compareWorlds(logic, frame);
        if (host && state.canAdvance()) {
            takeOutTheSilentAndTheVoted(frame);
        } else if (state.canAdvance()) {
            letGoOfASilentRelay(frame);
        }
        waiting = state.canAdvance() ? awaited(frame) : List.of();

        // compareWorlds may have just stopped the game, so the state is re-checked
        // here rather than only on the way in.
        if (!state.canAdvance() || !scheduler.isFrameReady(frame)) {
            return false;
        }
        tellWhoLeft(frame);
        for (var command : scheduler.takeCommands(frame)) {
            logic.issueCommand(command);
        }
        nextFrame = frame + 1;
        history.headMap(frame - HISTORY_FRAMES).clear();
        return true;
    }

    /**
     * The game found again through {@code relay}: talk through it from now on, and send it everything held for the
     * frames still in play, then say so. A new relay waits for each peer that reached it to say the same before it
     * decides who is gone.
     */
    private void moveTo(RelayFallback.Relay relay) {
        transport = relay.transport();
        host = relay.relaying();
        othersHeardAt = clock.getAsLong();
        relayStepped = false;
        relayDropped = false;
        transport.subscribe(this::receive);
        transport.onLinkLost(lostLinks::add);
        if (host) {
            awaitingResent.addAll(relay.reached());
            goneOnceResent.add(lostRelay);
            for (var player : scheduler.getPlayers()) {
                if (player != localPlayer && player != lostRelay && scheduler.isExpectedAt(nextFrame, player)
                        && !relay.reached().contains(player)) {
                    goneOnceResent.add(player); // never found its way to this relay
                }
            }
        }
        for (var packets : List.copyOf(history.values())) {
            for (var packet : new java.util.TreeMap<>(packets).values()) {
                transport.send(packet);
            }
        }
        transport.send(new Resent(localPlayer));
    }

    /** For a new relay whose peers have all sent what they held: the old relay, and the unreached, are gone now. */
    private void retireOnceAllHaveResent(int frame) {
        if (!host || goneOnceResent.isEmpty() || !awaitingResent.isEmpty()) {
            return;
        }
        lostLinks.addAll(goneOnceResent);
        goneOnceResent.clear();
        handleLostLinks(frame);
    }

    /** Those still in whose packet for {@code frame} has not come, and how long since each was heard from. */
    private List<Waiting> awaited(int frame) {
        long now = clock.getAsLong();
        var awaited = new ArrayList<Waiting>();
        for (var player : new java.util.TreeSet<>(scheduler.getPlayers())) {
            if (scheduler.isExpectedAt(frame, player) && !scheduler.hasSubmitted(frame, player)) {
                awaited.add(new Waiting(player, now - lastHeard.getOrDefault(player, startedAt)));
            }
        }
        return awaited;
    }

    /** The relay's decisions: those silent past the limit while this frame waits on them, and those voted out. */
    private void takeOutTheSilentAndTheVoted(int frame) {
        if (silenceLimitMillis > 0) {
            for (var one : awaited(frame)) {
                if (one.silentMillis() > silenceLimitMillis) {
                    takeOut(one.player(), frame);
                }
            }
        }
        Integer voted;
        while ((voted = votedOut.poll()) != null) {
            takeOut(voted, frame);
        }
    }

    /**
     * For a guest given a limit: a relay that has sent nothing at all for the limit while a frame waits — hung, asleep,
     * off its network with the connection open — is let go as one whose link closed, so the game is found again or
     * ends.
     */
    private void letGoOfASilentRelay(int frame) {
        if (relayLimitMillis <= 0 || !relayStepped || relayDropped || scheduler.isFrameReady(frame)
                || clock.getAsLong() - othersHeardAt <= relayLimitMillis) {
            return; // a relay not yet stepping may be loading still, for as long as it takes
        }
        relayDropped = true; // once: a transport that cannot let go is not told again every frame
        LOG.warning(() -> "the relay has said nothing for " + (clock.getAsLong() - othersHeardAt) + " ms");
        transport.drop(-1); // a guest's one link, its relay's: named by the transport as it reports it lost
    }

    /** Take a player out: his silence filled in and his leaving said — to him too — then his link let go. */
    private void takeOut(int player, int frame) {
        if (player == localPlayer || declaredGone.contains(player) || !scheduler.getPlayers().contains(player)
                || !scheduler.isExpectedAt(frame, player)) {
            return;
        }
        lostLinks.add(player);
        handleLostLinks(frame);
        transport.drop(player);
    }

    /** Those leaving from {@code frame}, or before it, told now — the same frame on every peer. */
    private void tellWhoLeft(int frame) {
        while (!leaving.isEmpty() && leaving.firstKey() <= frame) {
            for (var player : leaving.pollFirstEntry().getValue()) {
                for (var listener : leftListeners) {
                    listener.accept(player);
                }
            }
        }
    }

    private void disconnect() {
        state = SessionState.DISCONNECTED;
        for (var listener : lostConnectionListeners) {
            listener.run();
        }
    }

    private void submitLocal(int frame) {
        int target = frame + frameDelay;
        if (target < nextSubmitFrame) {
            return; // already sent for that frame
        }
        transport.send(new CommandPacket(target, localPlayer, List.copyOf(pending)));
        pending.clear();
        nextSubmitFrame = target + 1;
    }

    private void receive(NetMessage message) {
        switch (message) {
            case CommandPacket packet -> {
                if (!scheduler.getPlayers().contains(packet.playerIndex())
                        || primed && packet.frame() > nextFrame + frameDelay * MOST_AHEAD) {
                    // No peer can be that far ahead; taken in, a lost link would fill silence up to it, frame by frame.
                    LOG.warning(() -> "a packet no peer could have sent, ignored: player " + packet.playerIndex()
                            + ", frame " + packet.frame() + " with " + nextFrame + " next");
                    return;
                }
                lastHeard.put(packet.playerIndex(), clock.getAsLong());
                heardFrom(packet.playerIndex());
                relayStepped |= packet.playerIndex() != localPlayer;
                highestHeld.merge(packet.playerIndex(), packet.frame(), Math::max);
                if (packet.frame() < nextFrame) {
                    return; // a frame already run here: a resend's, after the relay moved
                }
                var own = ownOrders(packet);
                history.computeIfAbsent(packet.frame(), f -> new HashMap<>()).put(packet.playerIndex(), own);
                scheduler.submit(packet.frame(), packet.playerIndex(), own.commands());
            }
            case PeerLeft left -> {
                if (left.playerIndex() == localPlayer) {
                    disconnect(); // taken out by the relay: out of the game, not hunting for it
                    return;
                }
                scheduler.retirePlayer(left.playerIndex(), left.fromFrame());
                leaving.computeIfAbsent(left.fromFrame(), f -> new ArrayList<>()).add(left.playerIndex());
            }
            case Resent resent -> awaitingResent.remove(resent.playerIndex());
            case RoomClosed _ -> {
                if (state == SessionState.RUNNING) {
                    state = SessionState.CLOSED; // no relay to find again: it ended the game on purpose
                    closedListeners.forEach(Runnable::run);
                }
            }
            case SessionHalted halted ->
                    // The host found a divergence, possibly one this peer had no
                    // way to see. Its word is enough; stopping needs no second opinion.
                    halt(new Desync(halted.frame(), localPlayer, halted.expected(),
                            halted.playerIndex(), halted.actual()));
            case ChatLine line -> {
                heardFrom(line.sender());
                if (line.reaches(localPlayer)) {
                    for (var listener : chatListeners) {
                        listener.accept(line);
                    }
                }
            }
            case LoadProgress progress -> {
                lastHeard.put(progress.playerIndex(), clock.getAsLong()); // still loading is not silent
                heardFrom(progress.playerIndex());
                if (progress.playerIndex() != localPlayer) { // our own send echoes back
                    for (var listener : progressListeners) {
                        listener.accept(progress.playerIndex(), progress.percent());
                    }
                }
            }
            case FrameChecksum reported -> {
                heardFrom(reported.playerIndex());
                if (reported.playerIndex() != localPlayer) { // our own send echoes back
                    reportedChecksums
                            .computeIfAbsent(reported.frame(), f -> new HashMap<>())
                            .put(reported.playerIndex(), reported.checksum());
                    check(reported.frame(), reported.playerIndex(), reported.checksum());
                }
            }
        }
    }

    /**
     * {@code packet} without the orders it gives in another player's name: a peer orders only his own things. Left out
     * here, as every peer takes the packet in, so every peer runs the same orders.
     */
    private static CommandPacket ownOrders(CommandPacket packet) {
        var own = packet.commands().stream().filter(command -> command.playerIndex() == packet.playerIndex()).toList();
        if (own.size() == packet.commands().size()) {
            return packet;
        }
        LOG.warning(() -> "player " + packet.playerIndex() + " gave orders in another's name; left out: "
                + packet.commands());
        return new CommandPacket(packet.frame(), packet.playerIndex(), own);
    }

    /** Anything from another, through the relay: the relay is still there. */
    private void heardFrom(int player) {
        if (player != localPlayer) {
            othersHeardAt = clock.getAsLong();
        }
    }

    /**
     * Say what this peer thinks the world is, and check it against what everyone
     * else has said.
     *
     * <p>The world is hashed <em>before</em> the frame runs, which is exactly the
     * state after the previous frame — a point every peer passes through, and the
     * only one they can agree on without a post-step hook.
     */
    private void compareWorlds(GameLogic logic, int frame) {
        if (frame % CHECKSUM_INTERVAL != 0 || frame == lastCheckedFrame) {
            return; // not a checked frame, or already sent while stalling on this one
        }
        lastCheckedFrame = frame;
        long own = logic.checksum();
        ownChecksums.put(frame, own);
        transport.send(new FrameChecksum(frame, localPlayer, own));

        var reported = reportedChecksums.get(frame); // peers that got here first
        if (reported != null) {
            for (var entry : new java.util.TreeMap<>(reported).entrySet()) {
                check(frame, entry.getKey(), entry.getValue());
            }
        }
        forget(frame - CHECKSUM_HISTORY);
    }

    private void check(int frame, int otherPlayer, long theirs) {
        var own = ownChecksums.get(frame);
        if (own == null || own == theirs || desync != null) {
            return; // not there yet, agreed, or already reported
        }
        halt(new Desync(frame, localPlayer, own, otherPlayer, theirs));
        if (host) {
            // Say so to everyone. A peer that has not compared this frame yet, or
            // that agrees with whoever it happened to hear from, would otherwise
            // carry on playing a game the rest have left.
            transport.send(new SessionHalted(frame, otherPlayer, own, theirs));
        }
    }

    /**
     * Stop the game and say why.
     *
     * <p>Stopping is the point. A desync is not a glitch to ride out: the peers
     * are computing different worlds, so from here on every player would be making
     * decisions about a game only they can see. Better to end it where it broke.
     */
    private void halt(Desync found) {
        if (desync != null) {
            return;
        }
        desync = found;
        state = SessionState.DESYNCED;
        LOG.severe(found::toString);
        for (var listener : desyncListeners) {
            listener.accept(found);
        }
    }

    private void forget(int before) {
        ownChecksums.keySet().removeIf(frame -> frame < before);
        reportedChecksums.keySet().removeIf(frame -> frame < before);
    }

    /**
     * Turn dropped connections into a decision everyone can apply identically.
     *
     * <p>The missing player's silence is filled in up to {@code fromFrame} so the
     * frames already in flight can still run, and those filler packets go out over
     * the same relay as everything else — so no peer is left with a different idea
     * of what that player did before they vanished.
     */
    private void handleLostLinks(int frame) {
        if (lostLinks.isEmpty()) {
            return;
        }
        var lost = List.copyOf(lostLinks);
        lostLinks.clear();
        if (!host) {
            // A guest's only link is its relay. With a fallback it finds the game again; without, it stops.
            if (fallback == null || migrating != null) {
                disconnect();
                return;
            }
            lostRelay = lost.getFirst();
            var stillIn = new java.util.TreeSet<Integer>();
            for (var player : scheduler.getPlayers()) {
                if (player != lostRelay && scheduler.isExpectedAt(frame, player)) {
                    stillIn.add(player);
                }
            }
            migrating = java.util.concurrent.CompletableFuture.supplyAsync(
                    () -> fallback.reconnect(lostRelay, stillIn), job -> {
                        var finding = new Thread(job, "relay-fallback");
                        finding.setDaemon(true);
                        finding.start();
                    });
            return;
        }
        for (var player : lost) {
            if (!declaredGone.add(player)) {
                continue; // taken out already: its link closing now changes nothing
            }
            // Far enough ahead that nobody has run it — and past every packet of theirs anybody could have had, as
            // the relay has seen each: a frame some peer ran with their commands is a frame all run with them.
            // (Held no further than any peer can be ahead: a packet taken in before this peer knew its frame is unchecked.)
            int held = Math.min(highestHeld.getOrDefault(player, -1), frame + frameDelay * MOST_AHEAD);
            int fromFrame = Math.max(frame + frameDelay, held + 1);
            for (int f = frame; f < fromFrame; f++) {
                if (!scheduler.hasSubmitted(f, player)) {
                    transport.send(new CommandPacket(f, player, List.of()));
                }
            }
            transport.send(new PeerLeft(player, fromFrame));
        }
    }
}
