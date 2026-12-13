package se.metacraft.winter_dungeons.core.bridge;

import se.metacraft.winter_dungeons.core.boss.KrampusShapes;
import se.metacraft.winter_dungeons.core.geometry.Walk;

/**
 * How an Evil Snowman of the Bridge throws (SPEC.md section 16): flat, fast, leading its target, with a limited error.
 *
 * @param x     start velocity, in blocks per tick
 * @param ticks how long it flies to its target
 */
public record BridgeThrow(double x, double y, double z, int ticks) {
	/**
	 * @param dx    from the hand to the target now
	 * @param walk  the target's
	 * @param error random, normally distributed around 0
	 */
	public static BridgeThrow at(BridgeConfig config, double dx, double dy, double dz, Walk walk, double error) {
		int ticks = 0;
		double x = dx;
		double z = dz;
		for (int i = 0; i < 4; i++) {
			ticks = (int) Math.max(1, Math.ceil(Math.sqrt(x * x + dy * dy + z * z) / config.throwSpeed()));
			x = dx + walk.x() * ticks;
			z = dz + walk.z() * ticks;
		}
		double distance = Math.hypot(x, z);
		double off = error * Math.min(config.mostSpread(), config.spread() * distance) / Math.max(1e-6, distance);
		double[] v = KrampusShapes.lob(x + z * off, dy, z - x * off, config.gravity(), ticks);
		return new BridgeThrow(v[0], v[1], v[2], ticks);
	}
}
