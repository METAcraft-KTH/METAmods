package se.metacraft.winter_dungeons.core.dungeon;

/** A refused admin action. The message is shown to the admin as-is (after the chat prefix). */
public final class DungeonException extends RuntimeException {
	public DungeonException(String message) {
		super(message);
	}
}
