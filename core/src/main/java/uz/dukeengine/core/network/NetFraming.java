package uz.dukeengine.core.network;

/**
 * Puts a {@link NetMessage} on the wire and takes it off again: one message per
 * line, tagged with which plane it belongs to.
 *
 * <pre>
 * C &lt;whatever the game's PacketCodec produced&gt;
 * L &lt;playerIndex&gt; &lt;fromFrame&gt;
 * K &lt;playerIndex&gt; &lt;frame&gt; &lt;checksum&gt;
 * H &lt;frame&gt; &lt;playerIndex&gt; &lt;expected&gt; &lt;actual&gt;
 * P &lt;playerIndex&gt; &lt;percent&gt;
 * T &lt;sender&gt; &lt;recipients, joined by ':', or '-'&gt; &lt;text, URL-encoded&gt;
 * R &lt;playerIndex&gt;
 * E &lt;playerIndex&gt;
 * X &lt;sender&gt; &lt;a line of the game's own, beside the lock-step&gt;
 * </pre>
 *
 * <p>The engine owns this outer envelope and the control plane inside it; the
 * game owns only the command payload, through its {@link PacketCodec}. That
 * split is why membership can be managed for a game the engine knows nothing
 * about.
 *
 * <p>It is also the format a recording is written in — a replay is this same
 * stream of commands and checksums, kept instead of thrown away. See
 * {@code uz.dukeengine.core.replay}.
 */
public final class NetFraming {

    private static final char COMMANDS = 'C';
    private static final char LEFT = 'L';
    private static final char CHECKSUM = 'K';
    private static final char HALTED = 'H';
    private static final char PROGRESS = 'P';
    private static final char TALK = 'T';
    private static final char RESENT = 'R';
    private static final char CLOSED = 'E';
    private static final char ASIDE = 'X';

    private NetFraming() {
    }

    /** A line of the game's own, said beside the lock-step: a file on its way, that must not hold up the frames. */
    public record Aside(int sender, String text) {
    }

    /** @throws IllegalArgumentException if {@code text} breaks the line, which would end the link it is sent on */
    public static String aside(int sender, String text) {
        return ASIDE + " " + sender + " " + oneLine(text, "an aside");
    }

    public static boolean isAside(String line) {
        return line.length() > 1 && line.charAt(0) == ASIDE && line.charAt(1) == ' ';
    }

    /** @throws IllegalArgumentException if it says no sender */
    public static Aside asideOf(String line) {
        int space = line.indexOf(' ', 2);
        if (space < 0) {
            throw new IllegalArgumentException("malformed aside");
        }
        return new Aside(Integer.parseInt(line.substring(2, space)), line.substring(space + 1));
    }

    public static String encode(NetMessage message, PacketCodec codec) {
        return switch (message) {
            case CommandPacket packet -> COMMANDS + " " + oneLine(codec.encode(packet), "the game's PacketCodec");
            case PeerLeft left -> LEFT + " " + left.playerIndex() + " " + left.fromFrame();
            case FrameChecksum sum ->
                    CHECKSUM + " " + sum.playerIndex() + " " + sum.frame() + " " + sum.checksum();
            case SessionHalted halted -> HALTED + " " + halted.frame() + " " + halted.playerIndex()
                    + " " + halted.expected() + " " + halted.actual();
            case LoadProgress progress -> PROGRESS + " " + progress.playerIndex() + " " + progress.percent();
            case ChatLine line -> TALK + " " + line.sender() + " "
                    + (line.recipients().isEmpty() ? "-" : line.recipients().stream().map(String::valueOf)
                            .collect(java.util.stream.Collectors.joining(":")))
                    + " " + oneLine(java.net.URLEncoder.encode(line.text(), java.nio.charset.StandardCharsets.UTF_8),
                            "a chat line");
            case Resent resent -> RESENT + " " + resent.playerIndex();
            case RoomClosed closed -> CLOSED + " " + closed.playerIndex();
        };
    }

    /**
     * The text, if it is one line a channel reads: a break read as the end of a line on the other side makes the rest a
     * message nobody can read, and a line too long is the end of the channel — the link ended far from the cause.
     */
    private static String oneLine(String text, String from) {
        if (text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0) {
            throw new IllegalArgumentException(from + " gave a line break, which would end the link: " + text);
        }
        if (text.length() > LineChannel.MAX_LINE - 64) {
            throw new IllegalArgumentException(from + " gave a line of " + text.length() + " chars, over the most a"
                    + " channel reads (LineChannel.MAX_LINE)");
        }
        return text;
    }

    public static NetMessage decode(String line, PacketCodec codec) {
        if (line.length() < 2 || line.charAt(1) != ' ') {
            throw new IllegalArgumentException("malformed net message: " + line);
        }
        var body = line.substring(2);
        return switch (line.charAt(0)) {
            case COMMANDS -> codec.decode(body);
            case LEFT -> decodeLeft(body);
            case CHECKSUM -> decodeChecksum(body);
            case HALTED -> decodeHalted(body);
            case PROGRESS -> decodeProgress(body);
            case TALK -> decodeTalk(body);
            case RESENT -> new Resent(Integer.parseInt(body.trim()));
            case CLOSED -> new RoomClosed(Integer.parseInt(body.trim()));
            default -> throw new IllegalArgumentException("unknown net message kind: " + line);
        };
    }

    private static SessionHalted decodeHalted(String body) {
        var parts = fields(body, 4, "session-halted");
        return new SessionHalted(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                Long.parseLong(parts[2]), Long.parseLong(parts[3]));
    }

    private static LoadProgress decodeProgress(String body) {
        var parts = fields(body, 2, "load-progress");
        return new LoadProgress(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
    }

    private static ChatLine decodeTalk(String body) {
        var parts = fields(body, 3, "chat");
        var recipients = parts[1].equals("-") ? java.util.List.<Integer>of()
                : java.util.Arrays.stream(parts[1].split(":")).map(Integer::parseInt).toList();
        return new ChatLine(Integer.parseInt(parts[0]), recipients,
                java.net.URLDecoder.decode(parts[2], java.nio.charset.StandardCharsets.UTF_8));
    }

    private static PeerLeft decodeLeft(String body) {
        var parts = fields(body, 2, "peer-left");
        return new PeerLeft(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
    }

    private static FrameChecksum decodeChecksum(String body) {
        var parts = fields(body, 3, "checksum");
        return new FrameChecksum(Integer.parseInt(parts[1]), Integer.parseInt(parts[0]),
                Long.parseLong(parts[2]));
    }

    private static String[] fields(String body, int expected, String what) {
        var parts = body.split(" ", expected);
        if (parts.length != expected) {
            throw new IllegalArgumentException("malformed " + what + " message: " + body);
        }
        return parts;
    }

    /** Each listener told an aside, on a reader's thread: one that throws is logged, and neither ends the link. */
    static void tellAside(Iterable<java.util.function.BiConsumer<Integer, String>> listeners, int sender, String text) {
        for (var listener : listeners) {
            try {
                listener.accept(sender, text);
            } catch (RuntimeException e) {
                java.util.logging.Logger.getLogger(NetFraming.class.getName())
                        .log(java.util.logging.Level.WARNING, "an aside's listener threw", e);
            }
        }
    }
}
