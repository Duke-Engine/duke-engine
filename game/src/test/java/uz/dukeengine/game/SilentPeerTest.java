package uz.dukeengine.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * A peer that stops sending with its connection still open: waited for, and said so, then taken out by the host at
 * the limit the game set, or on its word, and the rest play on — the reference's DisconnectManager.
 */
class SilentPeerTest {

    private static final int TWO_PORT = 17831;
    private static final int THREE_PORT = 17832;
    private static final int FROZEN_HOST_PORT = 17833;
    private static final int CLOSED_PORT = 17834;

    @Test
    @Timeout(60)
    void aGuestThatGoesQuietIsWaitedForThenTakenOutAtTheHostsLimit() throws Exception {
        var sessions = HostLeavesTest.sessions(TWO_PORT, 2);
        var host = HostLeavesTest.watched(2, sessions.getFirst());
        var guest = HostLeavesTest.watched(2, sessions.get(1));
        sessions.getFirst().setSilenceLimit(Duration.ofSeconds(2));
        long giveUp = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        HostLeavesTest.stepUntil(List.of(host, guest), 300, giveUp);
        int guestStoppedAt = guest.frame(); // its machine hangs: stepped no more, its socket open

        int lastFrame = host.frame();
        int stalledAt = -1;
        long stalledSince = -1;
        long toldAfterMillis = -1;
        while (host.frame() < guestStoppedAt + 90 && System.nanoTime() < giveUp) {
            host.game().runHeadless(1);
            if (host.frame() != lastFrame) {
                lastFrame = host.frame();
                stalledSince = -1;
                continue;
            }
            if (stalledSince < 0) {
                stalledSince = System.nanoTime();
                stalledAt = Math.max(stalledAt, host.frame());
            }
            if (toldAfterMillis < 0 && sessions.getFirst().waitingFor().stream().anyMatch(w -> w.player() == 2)) {
                toldAfterMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - stalledSince);
            }
            Thread.sleep(2);
        }

        assertTrue(toldAfterMillis >= 0 && toldAfterMillis < 1000,
                "told it waits for the guest within a second of stopping: " + toldAfterMillis);
        assertTrue(host.frame() >= guestStoppedAt + 90, "and ran on once it took the guest out: " + host.frame());
        assertNotNull(host.leftAt().get(2), "told the guest left");
        assertTrue(host.leftAt().get(2) > stalledAt, "from a frame nobody had run: " + host.leftAt().get(2)
                + " past " + stalledAt);
        assertTrue(sessions.getFirst().waitingFor().isEmpty(), "waiting for nobody now");
        sessions.forEach(MultiplayerSession::close);
    }

    @Test
    @Timeout(60)
    void threePlayersTheHostTakesOneOutOnTheGamesWordAndTheOtherTwoRunOnAlike() throws Exception {
        var sessions = HostLeavesTest.sessions(THREE_PORT, 3);
        var host = HostLeavesTest.watched(3, sessions.getFirst());
        var two = HostLeavesTest.watched(3, sessions.get(1));
        var three = HostLeavesTest.watched(3, sessions.get(2));
        long giveUp = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        HostLeavesTest.stepUntil(List.of(host, two, three), 60, giveUp);

        sessions.getFirst().takeOut(3); // the vote on the waiting screen
        HostLeavesTest.stepUntil(List.of(host, two), 660, giveUp);
        three.game().runHeadless(5);

        assertTrue(host.frame() >= 660 && two.frame() >= 660, "the other two ran on");
        for (int frame = 1; frame < 660; frame++) {
            assertEquals(host.sums().get(frame), two.sums().get(frame), "the worlds parted at frame " + frame);
        }
        assertNotNull(host.leftAt().get(3), "told the third left");
        assertEquals(host.leftAt(), two.leftAt(), "on the same frame on both");
        assertTrue(sessions.get(2).isConnectionLost(), "and the third, told it was taken out, stopped");
        sessions.forEach(MultiplayerSession::close);
    }

    /** A host that hangs with its connection open: a guest given a limit lets it go and plays on as the relay. */
    @Test
    @Timeout(60)
    void aGuestLetsGoOfAHostThatGoesQuietAtTwiceItsLimit() throws Exception {
        var sessions = HostLeavesTest.sessions(FROZEN_HOST_PORT, 2);
        var host = HostLeavesTest.watched(2, sessions.getFirst());
        var guest = HostLeavesTest.watched(2, sessions.get(1));
        sessions.get(1).setSilenceLimit(Duration.ofMillis(500));
        long giveUp = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        HostLeavesTest.stepUntil(List.of(host, guest), 60, giveUp);
        int hostStoppedAt = host.frame(); // its machine hangs: stepped no more, its socket open

        long frozeAt = System.nanoTime();
        HostLeavesTest.stepUntil(List.of(guest), hostStoppedAt + 90, giveUp);
        long tookMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - frozeAt);

        assertTrue(guest.frame() >= hostStoppedAt + 90, "the guest ran on: " + guest.frame());
        assertNotNull(guest.leftAt().get(1), "told the host left");
        assertTrue(tookMillis >= 1000, "not before twice its limit: " + tookMillis);
        sessions.forEach(MultiplayerSession::close);
    }

    /**
     * A host that closes the room on purpose is told so to the guest as it goes: the guest's game is over at once, as
     * closed and not as a connection lost, with no silence limit to wait out and no relay to find again.
     */
    @Test
    @Timeout(60)
    void aGuestIsToldAtOnceThatTheHostClosedTheRoom() throws Exception {
        var sessions = HostLeavesTest.sessions(CLOSED_PORT, 2);
        var host = HostLeavesTest.watched(2, sessions.getFirst());
        var guest = HostLeavesTest.watched(2, sessions.get(1));
        var closed = new java.util.concurrent.atomic.AtomicInteger();
        sessions.get(1).onRoomClosed(closed::incrementAndGet);
        long giveUp = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        HostLeavesTest.stepUntil(List.of(host, guest), 60, giveUp);

        long closedAt = System.nanoTime();
        sessions.getFirst().closeRoom();
        while (closed.get() == 0 && System.nanoTime() < giveUp) {
            guest.game().runHeadless(1);
            Thread.sleep(2);
        }

        assertEquals(1, closed.get(), "told once that the host closed the room");
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - closedAt) < 2000, "at once, not at a limit");
        assertEquals(uz.dukeengine.core.network.SessionState.CLOSED, sessions.get(1).getState());
        assertTrue(!sessions.get(1).isConnectionLost(), "closed on purpose is no connection lost");
        sessions.forEach(MultiplayerSession::close);
    }
}
