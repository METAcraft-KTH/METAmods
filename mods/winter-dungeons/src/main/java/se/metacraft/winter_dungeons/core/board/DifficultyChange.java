package se.metacraft.winter_dungeons.core.board;

import se.metacraft.winter_dungeons.core.dungeon.Difficulty;

/** A player changed a Dungeon's difficulty on its board; broadcast to the Queue Zone. */
public record DifficultyChange(String playerName, Difficulty difficulty) {
	/** {@code Alex set difficulty to Hard – countdown restarted} */
	public String text() {
		return playerName + " set difficulty to " + difficulty.displayName() + " – countdown restarted";
	}
}
