package se.metacraft.winter_dungeons.core.bridge;

/**
 * {@code rooms.bridge} in {@code config/dungeons.json} (SPEC.md section 16, Room 2): the Evil Snowmen. Distances are in
 * blocks, speeds in blocks per tick.
 *
 * @param health               of a snowman, before the party's and the difficulty's factors
 * @param damage               of a snowball
 * @param clawDamage           of a claw, as a multiple of {@code damage}
 * @param clawReach            how far a claw reaches
 * @param clawFrom             whoever is this close is clawed
 * @param knockback            speed away from a hit, always the same
 * @param knockbackUp          and upwards
 * @param hitboxScale          how much bigger than a vanilla mob it is
 * @param reach                how far it throws
 * @param aimHeight            where on a player's body it aims
 * @param throwSpeed           of a snowball
 * @param gravity              what a snowball falls faster each tick
 * @param spread               how far a throw goes astray sideways, per block it flies
 * @param mostSpread           and at most
 * @param barrageTicks         between the starts of two barrages, before the party's factor
 * @param shortestBarrageTicks and at least: the animation's 56 ticks and a breath
 * @param wakeDistance         the snowmen appear once somebody is this close to one of them
 */
public record BridgeConfig(double health, double damage, double clawDamage, double clawReach, double clawFrom,
		double knockback, double knockbackUp, double hitboxScale, double reach, double aimHeight, double throwSpeed,
		double gravity, double spread, double mostSpread, int barrageTicks, int shortestBarrageTicks, double wakeDistance) {
	private static final double BEYOND_REACH = 1.25;

	public static BridgeConfig defaults() {
		return new BridgeConfig(40, 6, 1.5, 3, 2.6, 0.7, 0.3, 1.2, 45, 1, 2.2, 0.012, 0.02, 0.5, 120, 60, 64);
	}

	/** Ticks from one barrage to the next. The party's factor is that of the snowmen's health. */
	public int barrageTicks(double factor) {
		return Math.max(shortestBarrageTicks, (int) Math.round(barrageTicks / factor));
	}

	/** After this long a throw that hit nothing is over: well beyond its reach. */
	public int mostTicks() {
		return (int) Math.ceil(reach / throwSpeed * BEYOND_REACH);
	}
}
