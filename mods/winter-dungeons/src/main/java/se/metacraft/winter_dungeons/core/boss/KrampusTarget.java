package se.metacraft.winter_dungeons.core.boss;

import java.util.function.IntUnaryOperator;

/** Whom Krampus goes for. He sticks to a choice for a few seconds, then chooses again. */
public final class KrampusTarget {
	/** From this many foes on, the nearest can't hold his attention alone. */
	static final int MANY = 4;
	/** With many foes, one choice in this many is somebody else. */
	static final int SOMEBODY_ELSE = 3;

	private KrampusTarget() {
	}

	/**
	 * @param foes   how many he can choose from, at least 1
	 * @param raging in Krampusnacht he picks anyone
	 * @param random random whole number from 0 up to (not including) its argument
	 * @return the chosen foe's place when they are sorted by distance; 0 = the nearest
	 */
	public static int choose(int foes, boolean raging, IntUnaryOperator random) {
		if (raging) {
			return random.applyAsInt(foes);
		}
		if (foes >= MANY && random.applyAsInt(SOMEBODY_ELSE) == 0) {
			return 1 + random.applyAsInt(foes - 1);
		}
		return 0;
	}
}
