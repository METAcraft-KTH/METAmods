package se.metacraft.winter_dungeons.core.queue;

import se.metacraft.winter_dungeons.core.util.Clock;

import java.util.List;
import java.util.UUID;

/**
 * The outcome of one Queue Zone tick: what the zone's players should see, and whether the Run starts.
 *
 * @param counted        counted players in entry order (for {@link Phase#START}: the new Participants)
 * @param full           players beyond the max, who aren't counted and see "is full"
 * @param remainingTicks countdown ticks left while {@link Phase#COUNTING}
 * @param blockers       counted players carrying restricted items, in entry order (non-empty only when
 *                       {@link Phase#BLOCKED})
 */
public record QueueStatus(Phase phase, List<UUID> counted, List<UUID> full, int remainingTicks, List<UUID> blockers) {
	private static final int FINAL_SECONDS = 5;

	public enum Phase {
		/** The Dungeon is closed: counted players see {@code Winter is closed}. */
		CLOSED,
		/** A Run is active: counted players see {@code Winter in progress – 4:12 left}. */
		LOCKED,
		/** No counted player in the zone. */
		EMPTY,
		/**
		 * Counted players carry restricted items, so no countdown runs: each of {@link #blockers()} sees
		 * {@code Remove restricted items: Ender Pearl, Elytra}, the other counted players see
		 * {@code Waiting: Alex has restricted items}. The countdown starts from full once the zone is clean.
		 */
		BLOCKED,
		/** The countdown is running. */
		COUNTING,
		/** The countdown reached 0, but the Rooms aren't ready: counted players see {@code Preparing the dungeon…}. */
		PREPARING,
		/** The countdown just reached 0: start a Run with {@link #counted()} as Participants. */
		START
	}

	public QueueStatus {
		counted = List.copyOf(counted);
		full = List.copyOf(full);
		blockers = List.copyOf(blockers);
	}

	public QueueStatus(Phase phase, List<UUID> counted, List<UUID> full, int remainingTicks) {
		this(phase, counted, full, remainingTicks, List.of());
	}

	/** Counted plus full players, e.g. for {@code Winter is full (6/6)}. */
	public int inZone() {
		return counted.size() + full.size();
	}

	public int secondsLeft() {
		return Clock.secondsLeft(remainingTicks);
	}

	/** In the last 5 seconds the action bar switches to the short {@code Winter – starting in 3}. */
	public boolean finalSeconds() {
		return phase == Phase.COUNTING && secondsLeft() <= FINAL_SECONDS;
	}

	/** Play the click sound this tick: a new second of the last five has just begun. */
	public boolean click() {
		return finalSeconds() && remainingTicks % Clock.TICKS_PER_SECOND == 0;
	}
}
