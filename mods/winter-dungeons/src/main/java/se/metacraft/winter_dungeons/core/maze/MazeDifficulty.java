package se.metacraft.winter_dungeons.core.maze;

/**
 * How one Difficulty makes the maze harder (SPEC.md section 16, Room 4), besides the mobs it scales everywhere.
 * Easy is the easiest a maze gets: no Difficulty may open more than {@link #MOST_LOOPS} of its walls, nor keep the
 * ornaments nearer than {@link #LEAST_REACH} of its longest way (user, 2026-12-05).
 *
 * @param loops          share of the walls between cells that are opened besides those a maze needs; fewer is harder
 * @param ornamentReach  the farthest ornament outside the rooms may lie at least this share of the maze's longest way
 *                       from the globe (0 to 1); the party's {@code farthestOrnament} counts when it is more
 * @param extraOrnaments ornaments on top of the party's
 */
public record MazeDifficulty(double loops, double ornamentReach, int extraOrnaments) {
	public static final double MOST_LOOPS = 0.1;
	public static final double LEAST_REACH = 0.5;
	public static final int MOST_EXTRA_ORNAMENTS = 20;

	/** Empty if fine, else what is wrong. */
	public String problem() {
		if (!(loops >= 0 && loops <= MOST_LOOPS)) {
			return "loops must be 0 to " + MOST_LOOPS + " (more would make the maze too easy)";
		}
		if (!(ornamentReach >= LEAST_REACH && ornamentReach <= 1)) {
			return "ornamentReach must be " + LEAST_REACH + " to 1";
		}
		if (extraOrnaments < 0 || extraOrnaments > MOST_EXTRA_ORNAMENTS) {
			return "extraOrnaments must be 0 to " + MOST_EXTRA_ORNAMENTS;
		}
		return "";
	}

	/** How far the farthest ornament outside the rooms may be, for a party that would have it at {@code party}. */
	public double farthestOrnament(double party) {
		return Math.max(party, ornamentReach);
	}
}
