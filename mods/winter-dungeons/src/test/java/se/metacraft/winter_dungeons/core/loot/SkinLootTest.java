package se.metacraft.winter_dungeons.core.loot;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import se.metacraft.winter_dungeons.core.score.Rank;

import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Skins in the loot ceremony's chests by the party's rank (SPEC.md section 21). */
class SkinLootTest {
	private static final int ROLLS = 200_000;

	@ParameterizedTest
	@CsvSource({"D,false,10,90,10,0", "C,false,25,80,18,2", "B,false,45,70,25,5", "A,false,65,67,25,8",
			"S,false,80,27,53,20", "S_PLUS,false,95,9,58,33", "D,true,13,87,13,0", "C,true,30,75,22,3",
			"B,true,52,65,29,6", "A,true,72,61,29,10", "S,true,86,21,54,25", "S_PLUS,true,98,6,53,41"})
	void chestsFollowTheOddsOfTheRank(Rank rank, boolean lucky, double skin, double common, double rare, double top) {
		int[] found = new int[SkinLoot.Tier.values().length];
		Random random = new Random(1);
		for (int i = 0; i < ROLLS; i++) {
			SkinLoot.roll(rank, lucky, random, id -> true).ifPresent(id -> found[tierOf(id).ordinal()]++);
		}
		double skins = found[0] + found[1] + found[2];
		assertEquals(skin, 100 * skins / ROLLS, 1);
		assertEquals(common, 100 * found[0] / skins, 1);
		assertEquals(rare, 100 * found[1] / skins, 1);
		assertEquals(top, 100 * found[2] / skins, 1);
	}

	@Test
	void skinsTheServerHasNotAreNeverDrawn() {
		Random random = new Random(1);
		for (int i = 0; i < 10_000; i++) {
			Optional<String> skin = SkinLoot.roll(Rank.S_PLUS, false, random, id -> id.equals("yeti_head"));
			assertTrue(skin.isEmpty() || skin.get().equals("yeti_head"), skin.toString());
		}
		assertEquals(Optional.empty(), SkinLoot.roll(Rank.S_PLUS, false, random, id -> false));
	}

	private static SkinLoot.Tier tierOf(String skin) {
		for (SkinLoot.Tier tier : SkinLoot.Tier.values()) {
			if (tier.skins().contains(skin)) {
				return tier;
			}
		}
		return fail("no tier has " + skin);
	}
}
