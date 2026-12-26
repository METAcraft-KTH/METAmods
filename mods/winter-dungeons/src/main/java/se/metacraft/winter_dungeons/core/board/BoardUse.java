package se.metacraft.winter_dungeons.core.board;

/**
 * A player using a Dungeon's Difficulty Board.
 *
 * @param playerName  shown in the zone broadcast ({@code Alex set difficulty to Hard ...})
 * @param locked      the Dungeon has an active Run
 * @param inQueueZone the player counts as being in the Dungeon's Queue Zone (inside it, Survival or Adventure)
 */
public record BoardUse(String playerName, boolean locked, boolean inQueueZone) {
}
