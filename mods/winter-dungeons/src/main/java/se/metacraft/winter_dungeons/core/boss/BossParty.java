package se.metacraft.winter_dungeons.core.boss;

import java.util.List;

/**
 * How Krampus is balanced for one party size, on Easy (SPEC.md section 5). Meant to be easiest with 3 players.
 *
 * @param health  health multiplier, for the whole party
 * @param minions fewest minions one summoning brings (sometimes one more, and one more in Krampusnacht)
 * @param damage  attack damage multiplier
 */
public record BossParty(double health, int minions, double damage) {
	/** For 1, 2, 3, ... players. Health per player is lowest with 3. */
	public static final List<BossParty> DEFAULTS = List.of(
			new BossParty(1.45, 3, 1.0),
			new BossParty(2.6, 4, 1.0),
			new BossParty(3.6, 6, 1.0),
			new BossParty(5.2, 8, 1.05),
			new BossParty(7.0, 10, 1.1),
			new BossParty(8.5, 11, 1.15));

	/** The row for a party. Bigger than the table: the last row, its health growing on as it did in the last step. */
	static BossParty of(List<BossParty> table, int players) {
		int size = table.size();
		if (players <= size) {
			return table.get(Math.max(1, players) - 1);
		}
		BossParty last = table.getLast();
		double step = size > 1 ? Math.max(0, last.health - table.get(size - 2).health) : last.health;
		return new BossParty(last.health + step * (players - size), last.minions, last.damage);
	}
}
