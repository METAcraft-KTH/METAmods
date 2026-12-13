package se.metacraft.winter_dungeons.core.queue;

import se.metacraft.winter_dungeons.core.run.EndCause;
import se.metacraft.winter_dungeons.core.util.Clock;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Who has just played which Dungeon and can't queue for it again yet (SPEC.md section 2; user, 2026-12-13). In real time,
 * so it also runs out while the player or the server is offline. It keeps when the Run ended, not when the wait is over:
 * a changed {@code cooldownMinutes} counts at once.
 */
public final class Cooldowns {
	private static final long MILLIS_PER_MINUTE = 60_000;
	private static final long MILLIS_PER_TICK = 1000 / Clock.TICKS_PER_SECOND;

	/** @param endedAt when the player's latest Run of this Dungeon ended, in epoch milliseconds */
	public record Played(String dungeon, UUID player, long endedAt) {
	}

	private final List<Played> played;

	public Cooldowns(Collection<Played> played) {
		this.played = new ArrayList<>(played);
	}

	public List<Played> all() {
		return List.copyOf(played);
	}

	/**
	 * A Run ended. Every Participant has to wait, also one who fell or left; after a cancelled Run nobody has to.
	 * Forgets everybody whose wait is over.
	 *
	 * @return whether anything changed
	 */
	public boolean runEnded(String dungeon, Collection<UUID> participants, EndCause cause, long now, int minutes) {
		if (cause == EndCause.CANCELLED) {
			return false;
		}
		played.removeIf(p -> left(p, now, minutes) == 0
				|| p.dungeon().equalsIgnoreCase(dungeon) && participants.contains(p.player()));
		participants.forEach(player -> played.add(new Played(dungeon, player, now)));
		return true;
	}

	/** Ticks until the player may queue for the Dungeon again; 0 if they may. */
	public long ticksLeft(String dungeon, UUID player, long now, int minutes) {
		long most = 0;
		for (Played p : played) {
			if (p.player().equals(player) && p.dungeon().equalsIgnoreCase(dungeon)) {
				most = Math.max(most, left(p, now, minutes));
			}
		}
		return (most + MILLIS_PER_TICK - 1) / MILLIS_PER_TICK;
	}

	/** In milliseconds; never more than the whole wait, should the computer's clock have been put back. */
	private static long left(Played played, long now, int minutes) {
		long wait = minutes * MILLIS_PER_MINUTE;
		return Math.clamp(played.endedAt() + wait - now, 0, wait);
	}
}
