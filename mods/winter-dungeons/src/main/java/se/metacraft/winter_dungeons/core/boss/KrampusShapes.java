package se.metacraft.winter_dungeons.core.boss;

/** Hit tests of Krampus' attacks on the ground plane. Yaw is Minecraft's: 0 = south (+Z), 90 = west (-X). */
public final class KrampusShapes {
	private KrampusShapes() {
	}

	/**
	 * Whether a target {@code dx, dz} away is in a cone (or arc) of this reach around {@code yaw}.
	 *
	 * @param halfAngle degrees to either side of {@code yaw}
	 * @param halfWidth the target's half width: its edge counts, not its middle
	 */
	public static boolean inCone(double dx, double dz, float yaw, double reach, double halfAngle, double halfWidth) {
		double distance = Math.hypot(dx, dz);
		if (distance - halfWidth > reach) {
			return false;
		}
		if (distance <= halfWidth + 0.5) {
			return true; // standing in him
		}
		double leeway = Math.toDegrees(Math.atan2(halfWidth, distance));
		return Math.abs(turn(yaw, yawTo(dx, dz))) <= halfAngle + leeway;
	}

	/**
	 * Whether a player jumps over a shockwave on the ground.
	 *
	 * @param above how far the feet are above the ground under them
	 */
	public static boolean jumpsOver(boolean onGround, double above) {
		return !onGround && above >= 0.4;
	}

	/**
	 * Start velocity of something thrown so that it has moved by {@code dx, dy, dz} after {@code ticks}, when it
	 * moves first and then loses {@code gravity} of its upward speed each tick.
	 */
	public static double[] lob(double dx, double dy, double dz, double gravity, int ticks) {
		return new double[] {dx / ticks, dy / ticks + gravity * (ticks - 1) / 2, dz / ticks};
	}

	/** The yaw that looks along {@code dx, dz}. */
	public static float yawTo(double dx, double dz) {
		return (float) Math.toDegrees(Math.atan2(-dx, dz));
	}

	/** Degrees to turn from one yaw to another the short way: -180 to 180. */
	public static float turn(float from, float to) {
		float d = (to - from) % 360;
		if (d >= 180) {
			d -= 360;
		} else if (d < -180) {
			d += 360;
		}
		return d;
	}

	/** {@code from} turned towards {@code to} by at most {@code most} degrees. */
	public static float turnTowards(float from, float to, float most) {
		return from + Math.max(-most, Math.min(most, turn(from, to)));
	}
}
