package se.metacraft.winter_dungeons.core.loot;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The loot ceremony's copper chests (SPEC.md section 21; user, 2026-12-16). */
class CopperChestsTest {
	private static final int ROLLS = 100_000;

	@ParameterizedTest
	@CsvSource({"0,0", "1,0", "1.5,0", "2,0.0073", "5,0.243", "8,0.7404", "9,0.9579", "10,1.2", "15,1.2", "-3,0"})
	void followsTheCurve(double presents, double chance) {
		assertEquals(chance, CopperChests.chance(presents), 1e-9);
	}

	@ParameterizedTest
	@CsvSource({"0,0", "5,0.243", "9,0.9579", "10,1.2"})
	void averageCountIsTheChance(int presents, double chance) {
		Random random = new Random(1);
		long total = 0;
		for (int i = 0; i < ROLLS; i++) {
			total += CopperChests.count(presents, random);
		}
		assertEquals(chance, (double) total / ROLLS, 0.01);
	}

	@Test
	void aboveOneIsOneCertainAndMaybeASecond() {
		Random random = new Random(2);
		for (int i = 0; i < 1000; i++) {
			int count = CopperChests.count(10, random);
			assertTrue(count == 1 || count == 2, "count " + count);
		}
	}

	@Test
	void pickedChestsAreDistinctAndInRange() {
		Random random = new Random(3);
		for (int i = 0; i < 1000; i++) {
			Set<Integer> copper = CopperChests.choose(10, 5, random);
			assertTrue(copper.size() <= CopperChests.MAX);
			assertTrue(copper.stream().allMatch(chest -> chest >= 0 && chest < 5));
		}
		assertEquals(Set.of(), CopperChests.choose(0, 5, random));
	}
}
