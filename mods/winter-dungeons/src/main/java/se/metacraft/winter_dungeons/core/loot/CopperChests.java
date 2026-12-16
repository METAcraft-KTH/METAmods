package se.metacraft.winter_dungeons.core.loot;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

/**
 * The loot ceremony's boosted chests (SPEC.md section 21; user, 2026-12-16): copper chests among the five, with the
 * better odds of the old lucky chest. How many there are each turn comes from the presents the party turned in: from
 * {@link #chance} a whole part is certain and the rest is the chance of one more, at most {@link #MAX}. Everybody can
 * see which ones they are.
 */
public final class CopperChests {
	/** Never more of them in a turn. */
	public static final int MAX = 3;
	/** From this many presents on the curve stops rising. */
	private static final double PRESENTS_TOP = 10.0;
	/** Below this many presents there are none. */
	private static final double PRESENTS_FROM = 1.5;
	private static final double HEIGHT = 1.20;
	private static final double STEEPNESS = 1.8;

	private CopperChests() {
	}

	/**
	 * The user's curve: 0 up to 1.5 presents, then rising ever faster to 1.2 at 10. Rounded to 4 decimals. Above 1 one
	 * chest is certain and the rest is the chance of a second.
	 */
	public static double chance(double presents) {
		double clamped = Math.max(0.0, Math.min(PRESENTS_TOP, presents));
		double base = Math.max(0.0, clamped - PRESENTS_FROM) / (PRESENTS_TOP - PRESENTS_FROM);
		double value = HEIGHT * Math.pow(base, STEEPNESS);
		return Math.round(value * 10000.0) / 10000.0;
	}

	/** How many copper chests one turn has: the whole part of the chance, plus one more for what is left, at most {@link #MAX}. */
	public static int count(int presents, Random random) {
		double chance = chance(presents);
		int certain = (int) Math.floor(chance);
		int count = certain + (random.nextDouble() < chance - certain ? 1 : 0);
		return Math.min(MAX, count);
	}

	/** Which of {@code chests} chests are copper ones this turn; 0 is the leftmost. */
	public static Set<Integer> choose(int presents, int chests, Random random) {
		List<Integer> all = new ArrayList<>();
		for (int chest = 0; chest < chests; chest++) {
			all.add(chest);
		}
		Set<Integer> copper = new TreeSet<>();
		int count = Math.min(chests, count(presents, random));
		while (copper.size() < count) {
			copper.add(all.remove(random.nextInt(all.size())));
		}
		return copper;
	}
}
