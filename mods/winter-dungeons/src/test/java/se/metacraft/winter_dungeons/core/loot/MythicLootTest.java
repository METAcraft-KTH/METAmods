package se.metacraft.winter_dungeons.core.loot;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import se.metacraft.winter_dungeons.core.score.Rank;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class MythicLootTest {
	private static final int ROLLS = 200_000;

	@ParameterizedTest
	@CsvSource({"D,false,0", "C,false,0", "B,false,0", "A,false,0", "S,false,7", "S_PLUS,false,15",
			"D,true,0", "A,true,0", "S,true,9", "S_PLUS,true,19"})
	void onlyTheBestRanksFindThem(Rank rank, boolean lucky, double percent) {
		Map<String, Integer> found = new HashMap<>();
		Random random = new Random(1);
		for (int i = 0; i < ROLLS; i++) {
			MythicLoot.roll(rank, lucky, random).ifPresent(item -> found.merge(item, 1, Integer::sum));
		}
		for (String item : MythicLoot.ITEMS) {
			assertEquals(percent / 4, 100.0 * found.getOrDefault(item, 0) / ROLLS, 0.2, item);
		}
	}
}
