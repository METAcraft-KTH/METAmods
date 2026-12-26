package se.metacraft.winter_dungeons.core.util;

/** Game time in ticks (20 per second) and how it is shown to players. */
public final class Clock {
	public static final int TICKS_PER_SECOND = 20;

	private Clock() {
	}

	public static int ticks(int seconds) {
		return seconds * TICKS_PER_SECOND;
	}

	/** Whole seconds left, rounded up, so a countdown shows 30 until a full second has passed. */
	public static int secondsLeft(long ticks) {
		return (int) ((Math.max(0, ticks) + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND);
	}

	/** {@code m:ss}, e.g. {@code 8:42} or {@code 15:00}. */
	public static String format(long ticks) {
		int seconds = secondsLeft(ticks);
		return seconds / 60 + ":" + String.format("%02d", seconds % 60);
	}
}
