package se.metacraft.winter_dungeons.core.dungeon;

/**
 * A refused admin action. The message is shown to the admin as-is (after the chat prefix). Checked, so that a refusal
 * nobody handles can't take the server down.
 */
public final class DungeonException extends Exception {
	public DungeonException(String message) {
		super(message);
	}
}
