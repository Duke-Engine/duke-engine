package uz.dukeengine.core.network;

/**
 * The relay has closed the game on purpose — its player left, or ended it — and says so before its links close, so
 * every other peer ends at once as over, instead of taking the closing links for a lost relay to find again, or
 * waiting out the silence limit. Said by the relay alone, to the others alone ({@link Transport#closeRoom}).
 */
public record RoomClosed(int playerIndex) implements NetMessage {
}
