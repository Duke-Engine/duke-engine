package uz.dukeengine.core.network;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.Socket;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The host's end of a game: one connection per guest, and everything that
 * arrives on any of them is passed on to all the others.
 *
 * <p>Guests are not connected to each other — they only talk to the host, which
 * relays. That makes the host the single point where the message stream is put
 * in order, and that is the property the whole design rests on: every guest
 * receives exactly what the host received, in exactly the order the host saw it.
 * There is therefore one shared view of who said what, so when a peer drops
 * there is no doubt about which of its packets everybody had.
 *
 * <p>The price is that the host is special: its latency is nobody's problem but
 * everybody's advantage, and if it leaves the game ends. A full mesh trades that
 * for a connection between every pair and a port to open on every machine.
 */
public final class HostTransport implements Transport, AutoCloseable {

    private static final Logger LOG = Logger.getLogger(HostTransport.class.getName());

    /** One guest's connection: a socket's lines, or a channel of lines the game opened itself. */
    private static final class Link {
        final int playerIndex;
        final LineChannel channel;
        volatile boolean open = true;
        /** Still sending what it held for others, to a relay found again: read on its reader's thread only. */
        boolean resending;

        Link(int playerIndex, LineChannel channel) {
            this.playerIndex = playerIndex;
            this.channel = channel;
        }
    }

    /** Something that came in from a guest: a message, or the end of its link. */
    private record Arrival(int playerIndex, NetMessage message, String line) {
    }

    private final PacketCodec codec;
    private final boolean takesResends;
    private final Map<Integer, Link> links = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<Consumer<NetMessage>> listeners = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<IntConsumer> lostListeners = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<BiConsumer<Integer, String>> asides = new CopyOnWriteArrayList<>();

    /** Ordered per link by TCP, and drained on the game thread. */
    private final ConcurrentLinkedQueue<Arrival> inbox = new ConcurrentLinkedQueue<>();
    private volatile boolean running = true;

    public HostTransport(PacketCodec codec) {
        this(codec, false);
    }

    private HostTransport(PacketCodec codec, boolean takesResends) {
        this.codec = codec;
        this.takesResends = takesResends;
    }

    /**
     * A relay found again after the first has gone: each guest may first send others' packets it held, until it says
     * {@link Resent} — see {@link LockstepGate}.
     */
    public static HostTransport takingResends(PacketCodec codec) {
        return new HostTransport(codec, true);
    }

    /**
     * Take on a guest that has already been through the lobby handshake and been
     * told which player it is.
     */
    public void addGuest(int playerIndex, Socket socket) throws IOException {
        addGuest(playerIndex, LineChannel.over(socket));
    }

    /** The same, over a channel of lines the game opened itself — see {@link LineChannel}. */
    public void addGuest(int playerIndex, LineChannel channel) {
        var link = new Link(playerIndex, channel);
        link.resending = takesResends;
        links.put(playerIndex, link);
        var reader = new Thread(() -> readLoop(link), "lockstep-reader-" + playerIndex);
        reader.setDaemon(true);
        reader.start();
    }

    /** How many guests are still connected. */
    public int getGuestCount() {
        return links.size();
    }

    @Override
    public void subscribe(Consumer<NetMessage> listener) {
        listeners.add(listener);
    }

    @Override
    public void onLinkLost(IntConsumer listener) {
        lostListeners.add(listener);
    }

    @Override
    public void send(NetMessage message) {
        deliver(message); // local echo, on the game thread
        for (var link : links.values()) {
            write(link, message);
        }
    }

    @Override
    public void aside(int sender, String text) {
        var line = NetFraming.aside(sender, text);
        for (var link : links.values()) {
            writeLine(link, line);
        }
    }

    @Override
    public void closeRoom(int sender) {
        var line = NetFraming.encode(new RoomClosed(sender), codec);
        for (var link : links.values()) {
            writeLine(link, line);
        }
    }

    @Override
    public void onAside(BiConsumer<Integer, String> listener) {
        asides.add(listener);
    }

    /** The link to {@code playerIndex} let go at the next pump, after whatever arrived from it before. */
    @Override
    public void drop(int playerIndex) {
        inbox.add(new Arrival(playerIndex, null, null));
    }

    @Override
    public void pump() {
        Arrival arrival;
        while ((arrival = inbox.poll()) != null) {
            if (arrival.message() == null) {
                dropLink(arrival.playerIndex());
                continue;
            }
            // Relay before delivering locally: every guest ends up with the same
            // stream the host has, so the host's view is the shared view.
            relay(arrival);
            deliver(arrival.message());
        }
    }

    private void relay(Arrival arrival) {
        for (var link : links.values()) {
            if (link.playerIndex != arrival.playerIndex()) {
                writeLine(link, arrival.line());
            }
        }
    }

    private void dropLink(int playerIndex) {
        var link = links.remove(playerIndex);
        if (link == null) {
            return; // already gone
        }
        link.open = false;
        link.channel.close();
        for (var listener : lostListeners) {
            listener.accept(playerIndex);
        }
    }

    private void write(Link link, NetMessage message) {
        writeLine(link, NetFraming.encode(message, codec));
    }

    private void writeLine(Link link, String line) {
        if (!link.open) {
            return;
        }
        boolean sent;
        try {
            sent = link.channel.send(line);
        } catch (UncheckedIOException _) {
            sent = false;
        }
        if (!sent) {
            // A write failure is the same news as a read failure; queue it so it
            // is reported in order rather than in the middle of a send.
            link.open = false;
            inbox.add(new Arrival(link.playerIndex, null, null));
        }
    }

    private void deliver(NetMessage message) {
        for (var listener : listeners) {
            listener.accept(message);
        }
    }

    private void readLoop(Link link) {
        try {
            String line;
            while (running && link.open && (line = link.channel.receive()) != null) {
                if (NetFraming.isAside(line)) {
                    passOn(link, NetFraming.asideOf(line).text());
                    continue;
                }
                var message = NetFraming.decode(line, codec);
                if (!mayCome(link, message)) {
                    LOG.warning(() -> "guest " + link.playerIndex + " sent what is not its to send; let go: " + message);
                    break;
                }
                // Written as it will be relayed, here: a line that cannot be lets this guest go, not the game's thread.
                inbox.add(new Arrival(link.playerIndex, message, NetFraming.encode(message, codec)));
            }
        } catch (RuntimeException unreadable) {
            // a line nobody can read: without its end told, the game would wait on this guest for good
            LOG.log(Level.WARNING, "a line nobody can read from guest " + link.playerIndex + "; let go", unreadable);
        }
        inbox.add(new Arrival(link.playerIndex, null, null)); // the end of the link is the news
    }

    /**
     * Whether a guest may say this: only what a guest says, and only in its own name — a forged leaving, halt or
     * packet would be relayed to every machine as the host's word. Another's packets come only as a resend.
     */
    private static boolean mayCome(Link link, NetMessage message) {
        int self = link.playerIndex;
        return switch (message) {
            case CommandPacket packet -> packet.playerIndex() == self || link.resending;
            case FrameChecksum sum -> sum.playerIndex() == self;
            case LoadProgress progress -> progress.playerIndex() == self;
            case ChatLine line -> line.sender() == self;
            case Resent resent -> {
                link.resending = false;
                yield resent.playerIndex() == self;
            }
            case PeerLeft _, SessionHalted _, RoomClosed _ -> false;
        };
    }

    /** A guest's line to the others, in its own name whatever it claims. */
    private void passOn(Link from, String text) {
        var line = NetFraming.aside(from.playerIndex, text);
        for (var link : links.values()) {
            if (link != from) {
                writeLine(link, line);
            }
        }
        NetFraming.tellAside(asides, from.playerIndex, text);
    }

    @Override
    public void close() {
        running = false;
        for (var link : links.values()) {
            link.open = false;
            link.channel.close();
        }
        links.clear();
    }
}
