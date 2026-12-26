package se.metacraft.winter_dungeons.core.boss;

import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;

/**
 * How one Run scales its Boss, Krampus, compared to {@link KrampusStats} (SPEC.md section 5): Boss base multipliers, then the
 * difficulty's health/damage multipliers, then the party's row of the table ({@link BossParty}). Fixed at Run start.
 *
 * @param health max health multiplier (default solo Easy: 7.25, i.e. 1450 HP)
 * @param damage attack damage multiplier (default solo Easy: 1.5)
 * @param minions fewest minions one summoning brings, before the difficulty
 */
public record BossScaling(double health, double damage, int minions) {

	/** @param players number of Participants at Run start */
	public static BossScaling of(DungeonsConfig config, Difficulty difficulty, int players) {
		MobScaling mobs = MobScaling.of(config, difficulty, players);
		BossSettings boss = config.boss();
		BossParty party = BossParty.of(boss.players(), players);
		return new BossScaling(boss.healthMultiplier() * mobs.health() * party.health(),
				boss.damageMultiplier() * mobs.damage() * party.damage(), party.minions());
	}
}
