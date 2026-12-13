package se.metacraft.winter_dungeons.core.boss;

/**
 * Krampus before scaling, and how his scaled health fits into Minecraft. {@link BossScaling} multiplies these, so
 * solo on Easy with the default config he has 1450 HP and 18 attack damage.
 */
public final class KrampusStats {
	public static final double BASE_HEALTH = 200;
	public static final double BASE_DAMAGE = 12;
	/** Minecraft caps the max health attribute here. */
	public static final double HEALTH_CAP = 1024;

	private KrampusStats() {
	}

	/** Health multiplier to apply to {@link #BASE_HEALTH}, kept within Minecraft's cap. */
	public static double healthMultiplier(BossScaling scaling) {
		return Math.min(scaling.health(), HEALTH_CAP / BASE_HEALTH);
	}

	/** What incoming damage is multiplied by, so that health above the cap still counts. */
	public static double damageTaken(BossScaling scaling) {
		return Math.min(1, HEALTH_CAP / (BASE_HEALTH * scaling.health()));
	}
}
