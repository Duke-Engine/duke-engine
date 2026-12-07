package uz.dukeengine.core.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

/** The host's end: what a guest may say, and the end of a guest that says what is not its to say. */
class HostTransportTest {

    /** Packets of no commands, enough to carry a frame and a player. */
    static final PacketCodec CODEC = new PacketCodec() {
        @Override
        public String encode(CommandPacket packet) {
            return packet.frame() + " " + packet.playerIndex();
        }

        @Override
        public CommandPacket decode(String line) {
            var parts = line.split(" ");
            return new CommandPacket(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), List.of());
        }
    };

    private record Hosted(HostTransport host, LineChannel guest2, LineChannel guest3, List<NetMessage> heard,
            List<Integer> lost) {
    }

    private static Hosted hosted(HostTransport host) {
        var two = LineChannel.pair();
        var three = LineChannel.pair();
        host.addGuest(2, two[1]);
        host.addGuest(3, three[1]);
        var heard = new CopyOnWriteArrayList<NetMessage>();
        var lost = new CopyOnWriteArrayList<Integer>();
        host.subscribe(heard::add);
        host.onLinkLost(lost::add);
        return new Hosted(host, two[0], three[0], heard, lost);
    }

    private static void pumpUntil(HostTransport host, java.util.function.BooleanSupplier done)
            throws InterruptedException {
        long giveUp = System.nanoTime() + 5_000_000_000L;
        while (!done.getAsBoolean() && System.nanoTime() < giveUp) {
            host.pump();
            Thread.sleep(1);
        }
    }

    @Test
    void aGuestSpeakingInAnothersNameOrAsTheHostIsLetGo() throws InterruptedException {
        for (NetMessage forged : List.<NetMessage>of(
                new CommandPacket(5, 3, List.of()),
                new FrameChecksum(30, 3, 7L),
                new ChatLine(3, List.of(1), "it was him"),
                new PeerLeft(3, 10),
                new SessionHalted(30, 3, 1L, 2L),
                new RoomClosed(3))) {
            try (var host = new HostTransport(CODEC)) {
                var game = hosted(host);
                game.guest2().send(NetFraming.encode(new CommandPacket(4, 2, List.of()), CODEC));
                game.guest2().send(NetFraming.encode(forged, CODEC));
                pumpUntil(host, () -> !game.lost().isEmpty());

                assertEquals(List.of(2), game.lost(), "kept on after " + forged);
                assertEquals(List.of(new CommandPacket(4, 2, List.of())), game.heard(), "taken in: " + forged);
                assertEquals(NetFraming.encode(new CommandPacket(4, 2, List.of()), CODEC), game.guest3().receive());
                assertEquals(1, host.getGuestCount());
            }
        }
    }

    /** The relay's word that the room is closed on purpose: every guest reads it, nothing is echoed, and it is no guest's to say. */
    @Test
    void closingTheRoomIsToldToEveryGuestAndNotEchoed() throws InterruptedException {
        try (var host = new HostTransport(CODEC)) {
            var game = hosted(host);
            host.closeRoom(1);
            assertEquals(new RoomClosed(1), NetFraming.decode(game.guest2().receive(), CODEC));
            assertEquals(new RoomClosed(1), NetFraming.decode(game.guest3().receive(), CODEC));
            host.pump();
            assertTrue(game.heard().isEmpty(), "the host heard its own word back: " + game.heard());
        }
    }

    @Test
    void aGuestsOwnWordsAreTakenIn() throws InterruptedException {
        try (var host = new HostTransport(CODEC)) {
            var game = hosted(host);
            for (var own : List.<NetMessage>of(new CommandPacket(4, 2, List.of()), new FrameChecksum(30, 2, 7L),
                    new LoadProgress(2, 50), new ChatLine(2, List.of(3), "hi"))) {
                game.guest2().send(NetFraming.encode(own, CODEC));
            }
            pumpUntil(host, () -> game.heard().size() == 4);
            assertEquals(4, game.heard().size());
            assertTrue(game.lost().isEmpty());
        }
    }

    /** A relay found again takes the packets a guest held for others, until it says it has sent them all. */
    @Test
    void anothersPacketsComeOnlyAsAResend() throws InterruptedException {
        try (var host = HostTransport.takingResends(CODEC)) {
            var game = hosted(host);
            game.guest2().send(NetFraming.encode(new CommandPacket(4, 3, List.of()), CODEC));
            game.guest2().send(NetFraming.encode(new Resent(2), CODEC));
            game.guest2().send(NetFraming.encode(new CommandPacket(5, 3, List.of()), CODEC));
            pumpUntil(host, () -> !game.lost().isEmpty());

            assertEquals(List.of(new CommandPacket(4, 3, List.of()), new Resent(2)), game.heard());
            assertEquals(List.of(2), game.lost(), "a resend after its end");
        }
    }

    /**
     * A guest's line that would be too long to relay — its packet as the game's codec writes it again, or its chat line
     * encoded — lets that guest go on its reader's thread: never a throw on the game's, never a line too long for the
     * others' channels.
     */
    @Test
    void aLineThatWouldBeTooLongToRelayLetsItsGuestGo() throws InterruptedException {
        var swelling = new PacketCodec() {
            @Override
            public String encode(CommandPacket packet) {
                return CODEC.encode(packet) + (packet.frame() == 9 ? " " + "x".repeat(LineChannel.MAX_LINE) : "");
            }

            @Override
            public CommandPacket decode(String line) {
                return CODEC.decode(line);
            }
        };
        for (var said : List.of(NetFraming.encode(new CommandPacket(9, 2, List.of()), CODEC),
                "T 2 - " + "\u00e9".repeat(200_000))) {
            try (var host = new HostTransport(swelling)) {
                var game = hosted(host);
                game.guest2().send(said);
                pumpUntil(host, () -> !game.lost().isEmpty());

                assertEquals(List.of(2), game.lost(), "kept on");
                assertTrue(game.heard().isEmpty(), "taken in");
                game.guest3().close();
                assertEquals(null, game.guest3().receive(), "relayed");
            }
        }
    }
}
