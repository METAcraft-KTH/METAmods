package se.metacraft.winter_dungeons.core.boss;

import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Side;

import java.util.Collection;

/**
 * The cut scene at the Boss arena (SPEC.md section 18; user, 2026-12-11): once the whole party is in the arena's
 * porch, everybody watches through one camera as Krampus appears in the ring, and is then put down in it.
 *
 * <p>The camera: high above the porch looking down at the middle, then round the middle at a fall-off height while
 * Krampus appears, and closer at the end. Angles as Minecraft's (yaw 0 = south, pitch down positive).
 */
public final class ArenaCutScene {
	/** How long it lasts. */
	public static final int TICKS = 200;
	/** When Krampus appears (his Trigger fires). */
	public static final int BOSS_AT = 60;
	/** When his name is shown. */
	public static final int TITLE_AT = 75;
	/** How high above the floor the camera looks: about Krampus' chest. */
	static final double LOOK_HEIGHT = 3;
	private static final double START_DISTANCE = 26;
	private static final double START_HEIGHT = 14;
	private static final double ORBIT_DISTANCE = 15;
	private static final double ORBIT_HEIGHT = 5;
	private static final double END_DISTANCE = 9;
	private static final double END_HEIGHT = 4.5;
	/** The share of the scene the approach from the porch takes; then the orbit; the last part closes in. */
	private static final double APPROACH = 0.3;
	private static final double CLOSING = 0.8;
	/** How far round the middle the camera goes, in degrees. */
	private static final double SWEEP = 200;

	/** Where the camera is and where it looks. */
	public record Pose(double x, double y, double z, float yaw, float pitch) {
	}

	private final double middleX;
	private final double middleY;
	private final double middleZ;
	/** The angle (radians, in the x-z plane) from the middle towards the porch. */
	private final double porchAngle;

	/**
	 * @param middleX   the middle of the floor (block centre)
	 * @param middleY   feet on the floor
	 * @param porchSide the way from the middle to the porch
	 */
	public ArenaCutScene(double middleX, double middleY, double middleZ, Side porchSide) {
		this.middleX = middleX;
		this.middleY = middleY;
		this.middleZ = middleZ;
		this.porchAngle = Math.atan2(porchSide.dz(), porchSide.dx());
	}

	/** Whether the whole party is there: every living, online Participant inside the porch (and somebody at all). */
	public static boolean allGathered(Collection<Point> living, BlockBox waiting) {
		return !living.isEmpty() && living.stream().allMatch(waiting::contains);
	}

	/** The camera at that tick of the scene (0 to {@link #TICKS}). */
	public Pose at(int tick) {
		double t = Math.clamp((double) tick / TICKS, 0, 1);
		double distance;
		double height;
		double angle;
		if (t < APPROACH) {
			double s = smooth(t / APPROACH);
			distance = lerp(START_DISTANCE, ORBIT_DISTANCE, s);
			height = lerp(START_HEIGHT, ORBIT_HEIGHT, s);
			angle = porchAngle;
		} else {
			double s = (t - APPROACH) / (1 - APPROACH);
			angle = porchAngle + Math.toRadians(SWEEP) * smooth(s);
			double closing = t < CLOSING ? 0 : smooth((t - CLOSING) / (1 - CLOSING));
			distance = lerp(ORBIT_DISTANCE, END_DISTANCE, closing);
			height = lerp(ORBIT_HEIGHT, END_HEIGHT, closing);
		}
		double x = middleX + Math.cos(angle) * distance;
		double z = middleZ + Math.sin(angle) * distance;
		double y = middleY + height;
		return new Pose(x, y, z, yaw(middleX - x, middleZ - z), pitch(middleY + LOOK_HEIGHT - y, Math.hypot(middleX - x,
				middleZ - z)));
	}

	/** The yaw of somebody looking along dx, dz. */
	static float yaw(double dx, double dz) {
		return (float) Math.toDegrees(Math.atan2(-dx, dz));
	}

	static float pitch(double dy, double flat) {
		return (float) -Math.toDegrees(Math.atan2(dy, flat));
	}

	private static double lerp(double a, double b, double s) {
		return a + (b - a) * s;
	}

	private static double smooth(double s) {
		return s * s * (3 - 2 * s);
	}
}
