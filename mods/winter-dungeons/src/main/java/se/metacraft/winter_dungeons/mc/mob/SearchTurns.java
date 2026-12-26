package se.metacraft.winter_dungeons.mc.mob;

/**
 * Whose turn it is to look for a way: only a few mobs may each tick, however many there are, as a search is expensive.
 * First come, first served, so none is left standing. A turn that isn't used is lost.
 */
public final class SearchTurns {
	private static final int PER_TICK = 2;

	/** The latest tick with turns given out, and how many. */
	private int tick;
	private int given;

	/** Takes the next free turn, and returns its tick: now, or soon. */
	public int take(int now) {
		if (tick < now) {
			tick = now;
			given = 0;
		} else if (given == PER_TICK) {
			tick++;
			given = 0;
		}
		given++;
		return tick;
	}
}
