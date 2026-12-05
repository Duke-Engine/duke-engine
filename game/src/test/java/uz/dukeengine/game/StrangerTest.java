package uz.dukeengine.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import uz.dukeengine.core.network.LineChannel;

/** One connection that is not a guest — a stranger, a port scan, a silence — sends no seated guest home. */
class StrangerTest {

    private static final int PORT = 17834;

    @Test
    @Timeout(30)
    void strangersAtTheHostsPortAreLetGoAndTheLobbyFills() throws Exception {
        var hosted = new AtomicReference<MultiplayerSession>();
        var failed = new AtomicReference<Exception>();
        var hosting = new Thread(() -> {
            try (var server = new ServerSocket(PORT)) {
                hosted.set(MultiplayerSession.host(server, 3, "", null));
            } catch (Exception e) {
                failed.set(e);
            }
        }, "stranger-host");
        hosting.start();
        Thread.sleep(200);
        var first = new AtomicReference<MultiplayerSession>();
        var joining = new Thread(() -> {
            try {
                first.set(MultiplayerSession.join("localhost", PORT));
            } catch (Exception e) {
                failed.set(e);
            }
        }, "stranger-guest");
        joining.start();
        Thread.sleep(200);
        var strangers = new ArrayList<Socket>();
        for (var hello : new String[] {"GET / HTTP/1.1", "DUKE-JOIN not-a-port", "DUKE-JOIN 99999999"}) {
            var stranger = new Socket("localhost", PORT);
            OutputStream out = stranger.getOutputStream();
            out.write((hello + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            strangers.add(stranger);
            Thread.sleep(100);
        }
        var second = MultiplayerSession.join("localhost", PORT);
        hosting.join(10_000);
        joining.join(10_000);

        assertNotNull(hosted.get(), () -> "the host gave up: " + failed.get());
        assertEquals(java.util.Set.of(2, 3), java.util.Set.of(first.get().getLocalPlayerIndex(),
                second.getLocalPlayerIndex()));
        for (var stranger : strangers) {
            assertEquals(-1, stranger.getInputStream().read(), "a stranger let go");
            stranger.close();
        }
        hosted.get().close();
        first.get().close();
        second.close();
    }

    @Test
    @Timeout(30)
    void aChannelThatSaysNothingIsLetGoAndTheNextIsSeated() throws Exception {
        var silent = LineChannel.pair();
        var guest = LineChannel.pair();
        var offered = new java.util.ArrayDeque<LineChannel>(java.util.List.of(silent[0], guest[0]));
        var hosted = new AtomicReference<MultiplayerSession>();
        var failed = new AtomicReference<Exception>();
        var hosting = new Thread(() -> {
            try {
                hosted.set(MultiplayerSession.host(offered::poll, 2, "", null));
            } catch (Exception e) {
                failed.set(e);
            }
        }, "silent-host");
        hosting.start();
        var joined = MultiplayerSession.join(guest[1]);
        hosting.join(10_000);

        assertNotNull(hosted.get(), () -> "the host gave up: " + failed.get());
        assertEquals(2, joined.getLocalPlayerIndex());
        assertEquals(null, silent[1].receive(), "the silent one let go");
        hosted.get().close();
        joined.close();
    }

    @Test
    @Timeout(30)
    void aRelayClosesWhileAChannelSaysNothing() throws Exception {
        var relay = new MultiplayerRelay(2, "");
        var silent = LineChannel.pair();
        var admitting = new Thread(() -> {
            try {
                relay.admit(silent[0]);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }, "silent-admit");
        admitting.start();
        Thread.sleep(200);
        org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(1), relay::close,
                "close waited on the silent channel");
        admitting.join(10_000);
        assertTrue(!admitting.isAlive(), "and the admit let it go in time");
    }

    /** Guests given as a list that a stranger used up: the lobby ends as a lobby does, with an IOException. */
    @Test
    @Timeout(30)
    void aListOfGuestsUsedUpByAStrangerEndsInAnIoException() {
        var stranger = LineChannel.pair();
        stranger[1].send("GET / HTTP/1.1");
        var offered = new java.util.ArrayDeque<LineChannel>(java.util.List.of(stranger[0]));
        org.junit.jupiter.api.Assertions.assertThrows(java.io.IOException.class,
                () -> MultiplayerSession.host(offered::remove, 2, "", null));
    }
}
