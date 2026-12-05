package uz.dukeengine.core.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A channel of lines, and a lock-step's link over one: its end told as a socket's is, after its last message. */
class LineChannelTest {

    @Test
    void aPairCarriesLinesInOrderAndItsEndOnceEitherEndCloses() {
        var ends = LineChannel.pair();
        ends[0].send("one");
        ends[0].send("two");
        ends[0].close();
        assertEquals("one", ends[1].receive());
        assertEquals("two", ends[1].receive());
        assertNull(ends[1].receive(), "then its end");
        assertFalse(ends[1].send("late"), "closed for both");
    }

    @Test
    void aLinkOverAClosedChannelIsLostAfterItsLastMessage() throws Exception {
        var ends = LineChannel.pair();
        var codec = new PacketCodec() {
            @Override
            public String encode(CommandPacket packet) {
                return "";
            }

            @Override
            public CommandPacket decode(String line) {
                return null;
            }
        };
        var link = SocketTransport.over(ends[1], codec, 1);
        var heard = new ArrayList<NetMessage>();
        var lost = new ArrayList<Integer>();
        link.subscribe(heard::add);
        link.onLinkLost(lost::add);
        ends[0].send(NetFraming.encode(new ChatLine(1, List.of(2), "hello"), codec));
        ends[0].close();
        long giveUp = System.nanoTime() + 5_000_000_000L;
        while (lost.isEmpty() && System.nanoTime() < giveUp) {
            link.pump();
            Thread.sleep(1);
        }
        assertEquals(1, heard.size(), "its last message first");
        assertEquals(List.of(1), lost, "then the lost link, once");
    }

    /** A line break in what is sent would end the link on the other side, far from the cause: refused where it is said. */
    @Test
    void aLineBreakIsRefusedWhereItIsSaid() {
        assertThrows(IllegalArgumentException.class, () -> NetFraming.aside(1, "two\nlines"));
        assertThrows(IllegalArgumentException.class, () -> NetFraming.aside(1, "two\rlines"));
        var breaking = new PacketCodec() {
            @Override
            public String encode(CommandPacket packet) {
                return "1 2\nC 3";
            }

            @Override
            public CommandPacket decode(String line) {
                return null;
            }
        };
        assertThrows(IllegalArgumentException.class,
                () -> NetFraming.encode(new CommandPacket(1, 2, List.of()), breaking));
    }

    /** A listener of asides that throws is the game's bug, not the end of the link the asides come on. */
    @Test
    void anAsideListenerThatThrowsLeavesTheLinkUp() throws Exception {
        var ends = LineChannel.pair();
        var link = SocketTransport.over(ends[1], HostTransportTest.CODEC, 1);
        var heard = new ArrayList<NetMessage>();
        var lost = new ArrayList<Integer>();
        link.subscribe(heard::add);
        link.onLinkLost(lost::add);
        link.onAside((who, text) -> {
            throw new IllegalStateException("the game's bug");
        });
        ends[0].send(NetFraming.aside(1, "a file on its way"));
        ends[0].send(NetFraming.encode(new ChatLine(1, List.of(2), "still here"), HostTransportTest.CODEC));
        long giveUp = System.nanoTime() + 5_000_000_000L;
        while (heard.isEmpty() && System.nanoTime() < giveUp) {
            link.pump();
            Thread.sleep(1);
        }
        assertEquals(1, heard.size(), "the line after the aside");
        assertTrue(lost.isEmpty());
        link.close();
    }

    /** A line that never ends — a stranger's, or a broken peer's — is the end of the channel, not of this machine's memory. */
    @Test
    void aSocketsLineLongerThanTheMostEndsTheChannel() throws Exception {
        try (var server = new java.net.ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress());
                var writer = new java.net.Socket(server.getInetAddress(), server.getLocalPort());
                var accepted = server.accept()) {
            var channel = LineChannel.over(accepted);
            var sending = new Thread(() -> {
                try {
                    var out = writer.getOutputStream();
                    out.write("short\r\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    var block = new byte[64 * 1024];
                    java.util.Arrays.fill(block, (byte) 'a');
                    for (int i = 0; i < 2 * LineChannel.MAX_LINE / block.length; i++) {
                        out.write(block);
                    }
                    out.write('\n');
                } catch (java.io.IOException closed) {
                    // the reader has hung up: the point
                }
            });
            sending.start();
            assertEquals("short", channel.receive());
            assertNull(channel.receive(), "the line over the most");
            sending.join(10_000);
            assertTrue(accepted.isClosed());
        }
    }
}
