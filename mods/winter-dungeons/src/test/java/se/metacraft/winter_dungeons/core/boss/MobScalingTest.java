package se.metacraft.winter_dungeons.core.boss;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.config.DifficultySettings;
import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MobScalingTest {
	private static final DungeonsConfig DEFAULTS = DungeonsConfig.defaults();

	@Test
	void soloNormalKeepsTheBaseCount() {
		assertEquals(3, MobScaling.of(DEFAULTS, Difficulty.EASY, 1).count(3));
	}

	@Test
	void countGrowsWithDifficultyAndFiftyPercentPerExtraPlayer() {
		// 4 x 2.0 x (1 + 0.5 x 3) = 20
		assertEquals(20, MobScaling.of(DEFAULTS, Difficulty.HARD, 4).count(4));
		// 3 x 1.5 x 1.5 = 6.75 -> 7
		assertEquals(7, MobScaling.of(DEFAULTS, Difficulty.NORMAL, 2).count(3));
	}

	@Test
	void countRoundsToTheNearestWholeNumberHalfUp() {
		// 1 x 1.5 x 1.0 = 1.5 -> 2
		assertEquals(2, MobScaling.of(DEFAULTS, Difficulty.NORMAL, 1).count(1));
		// 1 x 1.0 x 1.5 = 1.5 -> 2 ; 1 x 1.0 x 2.0 = 2
		assertEquals(2, MobScaling.of(DEFAULTS, Difficulty.EASY, 2).count(1));
		// 5 x 1.25 = 6.25 -> 6 (custom multiplier)
		assertEquals(6, MobScaling.of(withNormalCount(1.25), Difficulty.EASY, 1).count(5));
	}

	@Test
	void countIsAtLeastOne() {
		assertEquals(1, MobScaling.of(withNormalCount(0.1), Difficulty.EASY, 1).count(2));
	}

	@Test
	void countHasNoCap() {
		// 64 x 2.0 x (1 + 0.5 x 9) = 704
		assertEquals(704, MobScaling.of(DEFAULTS, Difficulty.HARD, 10).count(64));
	}

	@Test
	void healthAndDamageComeFromTheDifficultyOnly() {
		MobScaling hard = MobScaling.of(DEFAULTS, Difficulty.HARD, 4);
		assertEquals(2.0, hard.health());
		assertEquals(1.5, hard.damage());
		MobScaling medium = MobScaling.of(DEFAULTS, Difficulty.NORMAL, 1);
		assertEquals(1.5, medium.health());
		assertEquals(1.25, medium.damage());
	}

	private static DungeonsConfig withNormalCount(double countMultiplier) {
		DungeonsConfig d = DEFAULTS;
		return new DungeonsConfig(d.countdownSeconds(), d.extraPlayerBonus(), Map.of(
				Difficulty.EASY, new DifficultySettings(1.0, 1.0, countMultiplier, 1.0),
				Difficulty.NORMAL, d.difficulty(Difficulty.NORMAL),
				Difficulty.HARD, d.difficulty(Difficulty.HARD)), d.boss(), d.spectatorMode());
	}
}
