package se.metacraft.winter_dungeons.core.boss;

/**
 * The speed of one Krampus Charge: full speed until he hits somebody, then evenly slower until he stops; and he
 * brakes in time to never run further than {@link #MAX_DISTANCE}. The damage follows his speed.
 */
public final class KrampusCharge {
	/** Blocks. */
	public static final double MAX_DISTANCE = 25;
	/** Damage at full speed, in health points (6 hearts), ignoring armour. */
	public static final float FULL_DAMAGE = 12;
	/** Ticks from full speed to standing. */
	static final int BRAKE_TICKS = 14;

	private final double fullSpeed;
	private final double reach;
	private double speed;
	private boolean hit;

	/**
	 * @param fullSpeed blocks per tick
	 * @param reach     how far he means to run, at most {@link #MAX_DISTANCE}
	 */
	public KrampusCharge(double fullSpeed, double reach) {
		this.fullSpeed = fullSpeed;
		this.reach = Math.min(reach, MAX_DISTANCE);
		this.speed = fullSpeed;
	}

	/** He ran into somebody: from now on he slows down. */
	public void hitSomebody() {
		hit = true;
	}

	public boolean hasHit() {
		return hit;
	}

	/** This tick's speed after having run {@code travelled} blocks; 0 = he has stopped. */
	public double tick(double travelled) {
		double brake = fullSpeed / BRAKE_TICKS;
		if (hit) {
			speed -= brake;
		}
		// The highest speed from which he can still stop within his reach.
		double left = Math.max(0, reach - travelled);
		speed = Math.min(left, Math.min(speed, Math.sqrt(2 * brake * left)));
		if (speed < fullSpeed * 0.05) {
			speed = 0;
		}
		return speed;
	}

	/** 1 at full speed, 0 standing. */
	public double force() {
		return speed / fullSpeed;
	}

	/** What being hit at this speed costs. */
	public float damage() {
		return (float) (FULL_DAMAGE * force());
	}
}
