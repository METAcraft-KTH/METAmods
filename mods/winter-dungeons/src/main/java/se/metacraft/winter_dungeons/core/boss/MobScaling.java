package se.metacraft.winter_dungeons.core.boss;

import se.metacraft.winter_dungeons.core.config.DifficultySettings;
import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;

/**
 * How one Run scales its mobs (SPEC.md section 5): the difficulty's health and damage multipliers, and the
 * mob count per spawn point. Fixed at Run start.
 *
 * @param countMultiplier difficulty count multiplier x party factor
 * @param health          max health multiplier for Run mobs
 * @param damage          attack damage multiplier for Run mobs
 * @param partyFactor     1 + bonus x (players - 1)
 */
public record MobScaling(double countMultiplier, double health, double damage, double partyFactor) {

	/** @param players number of Participants at Run start */
	public static MobScaling of(DungeonsConfig config, Difficulty difficulty, int players) {
		DifficultySettings settings = config.difficulty(difficulty);
		double partyFactor = 1 + config.extraPlayerBonus() * (Math.max(1, players) - 1);
		return new MobScaling(settings.mobCount() * partyFactor, settings.mobHealth(), settings.mobDamage(),
				partyFactor);
	}

	/** How much of the difficulty's extra mob count Krampus' minions get. Their health is the same on every difficulty. */
	private static final double MINION_SHARE = 0.25;

	/** The difficulty's count multiplier of Krampus' minions; the party's is in {@link BossParty}. */
	public double minionCount() {
		return 1 + (countMultiplier / partyFactor - 1) * MINION_SHARE;
	}

	/** round(base x count multiplier x party factor), at least 1, no cap. */
	public int count(int baseCount) {
		return (int) Math.max(1, Math.round(baseCount * countMultiplier));
	}
}
