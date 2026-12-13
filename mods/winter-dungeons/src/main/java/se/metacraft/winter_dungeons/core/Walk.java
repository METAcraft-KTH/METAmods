package se.metacraft.winter_dungeons.core;

/** How somebody walks: blocks per tick along x and z. */
public record Walk(double x, double z) {
	public static final Walk STANDING = new Walk(0, 0);

	double speed() {
		return Math.hypot(x, z);
	}

	/** The same way, not faster than that. */
	Walk atMost(double speed) {
		double slower = Math.min(1, speed / Math.max(1e-9, speed()));
		return new Walk(x * slower, z * slower);
	}
}
