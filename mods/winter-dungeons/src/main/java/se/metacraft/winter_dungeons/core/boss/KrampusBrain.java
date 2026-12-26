package se.metacraft.winter_dungeons.core.boss;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntUnaryOperator;

/**
 * Decides which attack Krampus uses next: what the phase allows, what reaches and what is off cooldown, weighted
 * by the phase. Only the whips may come twice in a row. While minions live only the Bell of Terror comes, every
 * time its cooldown is over. The claws ({@link #claws}) are asked separately: he uses them while waiting for the
 * next special attack.
 */
public final class KrampusBrain {
	/** Most minions one summoning brings. */
	public static final int MAX_MINIONS = 12;

	/**
	 * @param phase    current phase
	 * @param distance to the target in blocks
	 * @param sees     whether nothing solid is between him and the target
	 * @param minions  his living minions
	 */
	public record Situation(KrampusPhase phase, double distance, boolean sees, int minions) {
	}

	/** Random whole number from 0 up to (not including) its argument. */
	private final IntUnaryOperator random;
	private final Map<KrampusAttack, Long> readyAt = new EnumMap<>(KrampusAttack.class);
	private KrampusAttack last;

	public KrampusBrain(IntUnaryOperator random) {
		this.random = random;
	}

	/** The attack to start now, if any fits. Choosing it starts its cooldown. */
	public Optional<KrampusAttack> choose(Situation now, long tick) {
		List<KrampusAttack> options = new ArrayList<>();
		int total = 0;
		for (KrampusAttack attack : KrampusAttack.values()) {
			int weight = weight(attack, now.phase());
			if (weight > 0 && fits(attack, now, tick)) {
				options.add(attack);
				total += weight;
			}
		}
		if (options.isEmpty()) {
			return Optional.empty();
		}
		int pick = random.applyAsInt(total);
		KrampusAttack chosen = options.getLast();
		for (KrampusAttack attack : options) {
			pick -= weight(attack, now.phase());
			if (pick < 0) {
				chosen = attack;
				break;
			}
		}
		used(chosen, tick);
		return Optional.of(chosen);
	}

	/** He uses this attack now: its cooldown starts. */
	public void used(KrampusAttack attack, long tick) {
		last = attack;
		readyAt.put(attack, tick + attack.cooldownTicks());
	}

	/** Whether he claws now. Saying yes starts the cooldown. */
	public boolean claws(double distance, long tick) {
		if (!KrampusAttack.BASIC.inRange(distance) || tick < readyAt.getOrDefault(KrampusAttack.BASIC, Long.MIN_VALUE)) {
			return false;
		}
		readyAt.put(KrampusAttack.BASIC, tick + KrampusAttack.BASIC.cooldownTicks());
		return true;
	}

	private boolean fits(KrampusAttack attack, Situation now, long tick) {
		if (tick < readyAt.getOrDefault(attack, Long.MIN_VALUE) || !attack.inRange(now.distance())) {
			return false;
		}
		if (now.minions() > 0) {
			return attack == KrampusAttack.BELL_OF_TERROR;
		}
		return switch (attack) {
			case BASIC, CHAIN_WHIP, FIRE_WHIP -> true;
			case NAUGHTY_SACK -> attack != last;
			case HELLFIRE_BREATH, CHARGE -> attack != last && now.sees();
			case BELL_OF_TERROR -> attack != last;
		};
	}

	/** How likely an attack is in a phase; 0 = not used in it. */
	static int weight(KrampusAttack attack, KrampusPhase phase) {
		return switch (phase) {
			case HUNT -> switch (attack) {
				case CHAIN_WHIP -> 4;
				case HELLFIRE_BREATH, CHARGE -> 3;
				case BASIC, FIRE_WHIP, NAUGHTY_SACK, BELL_OF_TERROR -> 0;
			};
			case BELLS -> switch (attack) {
				case CHAIN_WHIP -> 3;
				case HELLFIRE_BREATH, CHARGE -> 2;
				case NAUGHTY_SACK, BELL_OF_TERROR -> 5;
				case BASIC, FIRE_WHIP -> 0;
			};
			case KRAMPUSNACHT -> switch (attack) {
				case FIRE_WHIP -> 5;
				case HELLFIRE_BREATH, CHARGE, NAUGHTY_SACK, BELL_OF_TERROR -> 3;
				case BASIC, CHAIN_WHIP -> 0;
			};
		};
	}

	/** His last minion died: only now the Naughty Sack's cooldown starts. */
	public void minionsDied(long tick) {
		readyAt.put(KrampusAttack.NAUGHTY_SACK, tick + KrampusAttack.NAUGHTY_SACK.cooldownTicks());
	}

	/**
	 * How many minions one summoning brings: the fewest or one more, plus one in Krampusnacht, times the factor.
	 *
	 * @param fewest for this party ({@link BossScaling#minions()})
	 * @param factor for this difficulty ({@link MobScaling#minionCount()})
	 */
	public static int minions(KrampusPhase phase, int fewest, double factor, IntUnaryOperator random) {
		int least = fewest + (phase == KrampusPhase.KRAMPUSNACHT ? 1 : 0);
		return (int) Math.min(Math.round((least + random.applyAsInt(2)) * factor), MAX_MINIONS);
	}

	/** Whether minions summoned in this phase are the stronger kind. */
	public static boolean strongMinions(KrampusPhase phase) {
		return phase == KrampusPhase.KRAMPUSNACHT;
	}
}
