package se.metacraft.winter_dungeons.core.boss;

/**
 * One shockwave of the Bell of Terror: a band growing outwards along the ground. It takes several ticks to pass a
 * player, who has to be in the air all that time: a jump is only long enough when it is timed, and the second wave
 * comes out of step with somebody who just keeps jumping.
 */
public final class KrampusWave {
	/** Blocks per tick. */
	static final double SPEED = 0.9;
	/** Blocks from its front to its back. */
	static final double THICKNESS = 4.8;

	private final double reach;
	private double radius;

	/** @param reach how far it goes, in blocks */
	public KrampusWave(double reach) {
		this.reach = reach;
	}

	/** Moves one tick on. */
	public void tick() {
		radius += SPEED;
	}

	public double front() {
		return Math.min(radius, reach);
	}

	public double back() {
		return Math.max(0, radius - THICKNESS);
	}

	/** Whether the band is under a target this far from its centre. */
	public boolean touches(double distance, double halfWidth) {
		return !over() && distance - halfWidth <= front() && distance + halfWidth >= back();
	}

	/** Whether it has run out completely. */
	public boolean over() {
		return radius - THICKNESS >= reach;
	}
}
