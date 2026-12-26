package se.metacraft.winter_dungeons.core.boss;

/** The phases of the Krampus fight, by remaining health. They only ever go forward. */
public enum KrampusPhase {
	/** Chain Whip, Hellfire Breath and Krampus Charge. */
	HUNT(1.0, 16, 0.28, 1.2f),
	/** From 50% health: Bell of Terror and Naughty Sack join in, often. */
	BELLS(0.5, 12, 0.3, 1.25f),
	/** From 25% health: Krampusnacht. */
	KRAMPUSNACHT(0.25, 6, 0.36, 1.4f);

	private final double startsAt;
	private final int pauseTicks;
	private final double speed;
	private final float attackSpeed;

	KrampusPhase(double startsAt, int pauseTicks, double speed, float attackSpeed) {
		this.startsAt = startsAt;
		this.pauseTicks = pauseTicks;
		this.speed = speed;
		this.attackSpeed = attackSpeed;
	}

	/** Ticks between two special attacks; he only claws in them. */
	public int pauseTicks() {
		return pauseTicks;
	}

	/** Movement speed attribute. */
	public double speed() {
		return speed;
	}

	/** How fast attacks play, 1 = as animated. */
	public float attackSpeed() {
		return attackSpeed;
	}

	/** The phase at this health, never earlier than this one (healing doesn't bring a phase back). */
	public KrampusPhase at(double healthFraction) {
		KrampusPhase phase = this;
		for (KrampusPhase later : values()) {
			if (later.ordinal() > phase.ordinal() && healthFraction <= later.startsAt) {
				phase = later;
			}
		}
		return phase;
	}
}
