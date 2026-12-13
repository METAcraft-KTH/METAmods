package se.metacraft.winter_dungeons.core.boss;

import java.util.List;

/**
 * Boss base multipliers compared to {@link KrampusStats}, before Difficulty and player scaling (SPEC.md section 5).
 *
 * @param players his balance for 1, 2, 3, ... Participants; at least one row
 */
public record BossSettings(double healthMultiplier, double damageMultiplier, List<BossParty> players) {
	public BossSettings {
		players = List.copyOf(players);
	}

	/** With the default balance by party size. */
	public BossSettings(double healthMultiplier, double damageMultiplier) {
		this(healthMultiplier, damageMultiplier, BossParty.DEFAULTS);
	}
}
