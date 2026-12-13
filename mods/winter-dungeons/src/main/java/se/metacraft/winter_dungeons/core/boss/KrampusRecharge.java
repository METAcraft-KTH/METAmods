package se.metacraft.winter_dungeons.core.boss;

/**
 * How Krampus heals off his living minions after the Naughty Sack: the more minions and the longer, the more,
 * but never more than a fixed share per recharge and per fight. Amounts are shares of his max health.
 */
public final class KrampusRecharge {
	/** Longest one recharge can last. */
	public static final int MAX_TICKS = 160;
	/** Healed per living minion per second. */
	public static final double PER_MINION_SECOND = 0.004;
	/** Most one recharge heals. */
	public static final double PER_RECHARGE = 0.08;
	/** Most all recharges of a fight heal together. */
	public static final double PER_FIGHT = 0.2;

	private int ticks;
	private double healedNow;
	private double healedBefore;

	/** Begins another recharge. */
	public void begin() {
		ticks = 0;
		healedBefore += healedNow;
		healedNow = 0;
	}

	/** Whether a recharge would heal anything at all. */
	public boolean worthwhile(int minions) {
		return minions > 0 && left() > 1e-9;
	}

	/** One tick: the share of max health to heal. */
	public double tick(int minions) {
		ticks++;
		double heal = Math.max(0, Math.min(minions * PER_MINION_SECOND / 20, left()));
		healedNow += heal;
		return heal;
	}

	/** Whether this recharge is finished: time up, healed enough, or no minion left. */
	public boolean over(int minions) {
		return ticks >= MAX_TICKS || !worthwhile(minions);
	}

	private double left() {
		return Math.min(PER_RECHARGE - healedNow, PER_FIGHT - healedBefore - healedNow);
	}
}
