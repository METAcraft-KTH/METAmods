package se.metacraft.winter_dungeons.core.loot;

import se.metacraft.winter_dungeons.core.score.Rank;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.Predicate;

/**
 * Which of METAcraft Skins' winter skins a chest of the loot ceremony holds (SPEC.md section 21; user, 2026-12-13): the
 * better the party's {@link Rank}, the likelier a skin, and the likelier a rare one. Every chest rolls for itself.
 */
public final class SkinLoot {
	/**
	 * How rare a skin is. All skins of one tier are equally likely. The tiers are the Winter Skin Box's
	 * weights; the candy cane axe, hoe and shovel aren't in that box, only here.
	 */
	public enum Tier {
		COMMON("frozen_head", "gift_box_head", "gingerbread_head", "hot_cocoa_mug", "nutcracker_shako", "santa_hat",
				"snow_globe", "trapper_hat"),
		RARE("christmas_tree_hat", "lucia_crown", "penguin_hat", "polar_bear_hat", "reindeer_antlers", "snowed_in"),
		TOP("candy_cane_axe", "candy_cane_hoe", "candy_cane_pickaxe", "candy_cane_shovel", "candy_sword", "icicle_blade",
				"jingle_bell_mace", "yeti_head");

		private final List<String> skins;

		Tier(String... skins) {
			this.skins = List.of(skins);
		}

		/** Skin ids. */
		public List<String> skins() {
			return skins;
		}
	}

	/**
	 * In percent.
	 *
	 * @param skin   chance that a chest holds a skin
	 * @param common chance that a skin is a common one; {@code common}, {@code rare} and {@code top} add up to 100
	 */
	public record Odds(int skin, int common, int rare, int top) {
		public Odds {
			if (skin < 0 || skin > 100 || common < 0 || rare < 0 || top < 0 || common + rare + top != 100) {
				throw new IllegalArgumentException("bad odds");
			}
		}
	}

	private static final Map<Rank, Odds> ODDS = Map.of(
			Rank.D, new Odds(10, 90, 10, 0),
			Rank.C, new Odds(25, 80, 18, 2),
			Rank.B, new Odds(45, 70, 25, 5),
			Rank.A, new Odds(65, 67, 25, 8),
			Rank.S, new Odds(80, 27, 53, 20),
			Rank.S_PLUS, new Odds(95, 9, 58, 33));

	/**
	 * A copper chest ({@link CopperChests}; user, 2026-12-13: one of the five is a bit better; since 2026-12-16 earned with presents): somewhat likelier a skin, and a top one
	 * about a quarter likelier. What the rank can't get isn't in there either.
	 */
	private static final Map<Rank, Odds> LUCKY_ODDS = Map.of(
			Rank.D, new Odds(13, 87, 13, 0),
			Rank.C, new Odds(30, 75, 22, 3),
			Rank.B, new Odds(52, 65, 29, 6),
			Rank.A, new Odds(72, 61, 29, 10),
			Rank.S, new Odds(86, 21, 54, 25),
			Rank.S_PLUS, new Odds(98, 6, 53, 41));

	private SkinLoot() {
	}

	public static Odds odds(Rank rank, boolean lucky) {
		return (lucky ? LUCKY_ODDS : ODDS).get(rank);
	}

	/**
	 * The skin in one chest; empty if it holds normal loot.
	 *
	 * @param lucky  whether it is a copper chest
	 * @param usable whether the server has this skin; one it hasn't is never drawn, and the others of its tier get
	 *               likelier
	 */
	public static Optional<String> roll(Rank rank, boolean lucky, Random random, Predicate<String> usable) {
		Odds odds = odds(rank, lucky);
		if (random.nextInt(100) >= odds.skin()) {
			return Optional.empty();
		}
		int roll = random.nextInt(100);
		Tier tier = roll < odds.common() ? Tier.COMMON : roll < odds.common() + odds.rare() ? Tier.RARE : Tier.TOP;
		List<String> skins = tier.skins().stream().filter(usable).toList();
		return skins.isEmpty() ? Optional.empty() : Optional.of(skins.get(random.nextInt(skins.size())));
	}
}
