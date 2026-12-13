package se.metacraft.winter_dungeons.core.run;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Respawning fallen Participants (SPEC.md section 4, Falling): 30 seconds after falling a Participant is brought
 * back next to a living Participant, but only while somebody else in the Run is still living. If nobody is, the
 * Run ends as Defeated anyway. Not saved: after a restart or reconnect the 30 seconds simply start again.
 */
public final class Respawns {
	/** 30 seconds. */
	public static final long DELAY_TICKS = 30 * 20;

	private final Map<UUID, Long> fellAt = new HashMap<>();

	/** The Participant fell now (starts their 30 seconds again). */
	public void fell(UUID player, long now) {
		fellAt.put(player, now);
	}

	/** Ticks until the fallen player may respawn. An unknown player (reconnect, restart) starts counting now. */
	public long remainingTicks(UUID player, long now) {
		long start = fellAt.computeIfAbsent(player, id -> now);
		return Math.max(0, start + DELAY_TICKS - now);
	}

	/** Their 30 seconds are up and some <b>other</b> Participant of the Run is living. */
	public boolean due(UUID player, Party party, long now) {
		return remainingTicks(player, now) == 0 && party.living().stream().anyMatch(id -> !id.equals(player));
	}

	public void forget(UUID player) {
		fellAt.remove(player);
	}
}
