package se.metacraft.winter_dungeons.core.run;

/** A player's game mode, as far as the rules care (SPEC.md section 2). */
public enum PlayerMode {
	SURVIVAL, ADVENTURE, CREATIVE, SPECTATOR;

	/** Only Survival and Adventure players count as being in a Queue Zone. */
	public boolean countsInQueue() {
		return this == SURVIVAL || this == ADVENTURE;
	}
}
