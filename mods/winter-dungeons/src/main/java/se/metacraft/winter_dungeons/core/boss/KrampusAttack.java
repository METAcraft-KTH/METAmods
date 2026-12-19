package se.metacraft.winter_dungeons.core.boss;

/** Krampus' attacks: the animation each plays, its own cooldown, and how far away its target may be. */
public enum KrampusAttack {
	/** Quick claw swipe, also between the special attacks. */
	BASIC("basic_attack", "basic_attack_rage", 18, 0, 4.2),
	/** Wide arc: damage, knockback, short slowness. */
	CHAIN_WHIP("chain_whip", "chain_whip", 60, 0, 7),
	/** Krampusnacht's Chain Whip: two burning sweeps, then a burst of fire. */
	FIRE_WHIP("rage_fire_whip", "rage_fire_whip", 70, 0, 7),
	/** Summons minions, standing on his spawn point. The cooldown starts when they are all dead. */
	NAUGHTY_SACK("naughty_sack", "naughty_sack", 600, 0, 40),
	/** Spins once around, breathing a circle of fire. */
	HELLFIRE_BREATH("hellfire_breath", "hellfire_breath", 160, 0, 14),
	/** Shockwaves around him after a glowing, ringing warning: damage and stun. */
	BELL_OF_TERROR("bell_of_terror", "bell_of_terror", 220, 0, 16),
	/** Charge that bends towards its target; a wall stuns him. */
	CHARGE("charge_start", "charge_start", 140, 5, 24);

	private final String animation;
	private final String rageAnimation;
	private final int cooldownTicks;
	private final double minRange;
	private final double maxRange;

	KrampusAttack(String animation, String rageAnimation, int cooldownTicks, double minRange, double maxRange) {
		this.animation = animation;
		this.rageAnimation = rageAnimation;
		this.cooldownTicks = cooldownTicks;
		this.minRange = minRange;
		this.maxRange = maxRange;
	}

	/** @param raging whether Krampusnacht has begun */
	public String animation(boolean raging) {
		return raging ? rageAnimation : animation;
	}

	public int cooldownTicks() {
		return cooldownTicks;
	}

	public boolean inRange(double distance) {
		return distance >= minRange && distance <= maxRange;
	}
}
