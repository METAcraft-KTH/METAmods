package se.metacraft.winter_dungeons.core.boss;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;

import static org.junit.jupiter.api.Assertions.*;

class BossScalingTest {
	private static final DungeonsConfig DEFAULTS = DungeonsConfig.defaults();
	/** A normal zombie. */
	private static final double ZOMBIE_HEALTH = 20;
	private static final double ZOMBIE_DAMAGE = 3;

	@Test
	void soloNormalBossHasItsRowOfTheTable() {
		BossScaling boss = BossScaling.of(DEFAULTS, Difficulty.EASY, 1);

		assertEquals(145, boss.health() * ZOMBIE_HEALTH, 1e-9);
		assertEquals(4.5, boss.damage() * ZOMBIE_DAMAGE, 1e-9);
	}

	@Test
	void fourPlayersOnHard() {
		// 100 x 2.0 x 5.2 = 1040; damage 4.5 x 1.5 x 1.05 = 7.0875
		BossScaling boss = BossScaling.of(DEFAULTS, Difficulty.HARD, 4);

		assertEquals(1040, boss.health() * ZOMBIE_HEALTH, 1e-9);
		assertEquals(7.0875, boss.damage() * ZOMBIE_DAMAGE, 1e-9);
	}

	@Test
	void mediumWithTwoPlayers() {
		// 100 x 1.5 x 2.6 = 390; 4.5 x 1.25 = 5.625
		BossScaling boss = BossScaling.of(DEFAULTS, Difficulty.NORMAL, 2);

		assertEquals(390, boss.health() * ZOMBIE_HEALTH, 1e-9);
		assertEquals(5.625, boss.damage() * ZOMBIE_DAMAGE, 1e-9);
	}

	@Test
	void threePlayersHaveTheLeastHealthEachAndItRisesBothWays() {
		double[] each = new double[9];
		for (int players = 1; players <= 8; players++) {
			each[players] = BossScaling.of(DEFAULTS, Difficulty.EASY, players).health() / players;
		}
		assertTrue(each[1] > each[2] && each[2] > each[3]);
		for (int players = 4; players <= 8; players++) {
			assertTrue(each[players] > each[players - 1], players + " players");
		}
	}

	@Test
	void partiesBeyondTheTableKeepGrowing() {
		// 7 players: 8.5 + 1.5
		assertEquals(10 * 5, BossScaling.of(DEFAULTS, Difficulty.EASY, 7).health(), 1e-9);
		assertEquals(11, BossScaling.of(DEFAULTS, Difficulty.EASY, 7).minions());
		assertEquals(1.5 * 1.15, BossScaling.of(DEFAULTS, Difficulty.EASY, 7).damage(), 1e-9);
	}

	@Test
	void bossBaseValuesComeFromTheConfig() {
		DungeonsConfig d = DEFAULTS;
		DungeonsConfig config = new DungeonsConfig(d.countdownSeconds(), d.extraPlayerBonus(), d.difficulties(),
				new BossSettings(10.0, 2.0, java.util.List.of(new BossParty(1, 3, 1))), d.spectatorMode());

		BossScaling boss = BossScaling.of(config, Difficulty.EASY, 1);

		assertEquals(200, boss.health() * ZOMBIE_HEALTH, 1e-9);
		assertEquals(6, boss.damage() * ZOMBIE_DAMAGE, 1e-9);
	}
}
