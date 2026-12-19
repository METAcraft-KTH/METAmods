package se.metacraft.winter_dungeons.core.run;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Cancelled Runs whose Participants weren't online to be told (SPEC.md section 4, End). Each such Participant stays
 * pending until their next login, when they are sent out with the matching notice. Two kinds:
 * <ul>
 * <li>Runs left active by a stop or crash: never resumed. At startup they are ended as Cancelled, which leaves their
 * Dungeons unlocked (they are never put back into {@link Runs}); the restart notice.</li>
 * <li>Runs an admin stopped while some Participants were offline; the admin-cancel notice.</li>
 * </ul>
 * Save {@link #pending()} and {@link #adminPending()} so the notices survive restarts.
 */
public final class RestartCancels {
	private final Map<UUID, Set<UUID>> pending = new HashMap<>();
	private final Map<UUID, Set<UUID>> adminPending = new HashMap<>();

	public RestartCancels() {
	}

	/** Restores the saved pending Participants (Run ID to players) of restart cancels only. */
	public RestartCancels(Map<UUID, Set<UUID>> saved) {
		this(saved, Map.of());
	}

	/** Restores the saved pending Participants (Run ID to players) of restart and admin cancels. */
	public RestartCancels(Map<UUID, Set<UUID>> restart, Map<UUID, Set<UUID>> admin) {
		restore(restart, pending);
		restore(admin, adminPending);
	}

	private static void restore(Map<UUID, Set<UUID>> saved, Map<UUID, Set<UUID>> into) {
		saved.forEach((run, players) -> {
			if (!players.isEmpty()) {
				into.put(run, new HashSet<>(players));
			}
		});
	}

	/** An admin stopped this Run: its Participants who are offline now get the admin-cancel notice on next login. */
	public void adminStopped(UUID runId, Party party) {
		Set<UUID> offline = new HashSet<>();
		party.members().stream().filter(m -> !m.online()).forEach(m -> offline.add(m.id()));
		if (!offline.isEmpty()) {
			adminPending.computeIfAbsent(runId, k -> new HashSet<>()).addAll(offline);
		}
	}

	/** Pending the admin-cancel notice for this Run. */
	public boolean isAdminPending(UUID runId, UUID player) {
		return adminPending.getOrDefault(runId, Set.of()).contains(player);
	}

	/** Ends the left-over Runs as Cancelled; their Participants get the notice on next login. */
	public List<LeftOverRun> cancelAtStartup(List<LeftOverRun> leftOvers) {
		for (LeftOverRun run : leftOvers) {
			if (!run.participants().isEmpty()) {
				pending.computeIfAbsent(run.runId(), k -> new HashSet<>()).addAll(run.participants());
			}
		}
		return List.copyOf(leftOvers);
	}

	public boolean isPending(UUID runId, UUID player) {
		return pending.getOrDefault(runId, Set.of()).contains(player);
	}

	/** This Participant has been sent out (and told); a Run is forgotten once all of them are. */
	public void sentOut(UUID runId, UUID player) {
		sentOut(pending, runId, player);
		sentOut(adminPending, runId, player);
	}

	private static void sentOut(Map<UUID, Set<UUID>> from, UUID runId, UUID player) {
		Set<UUID> players = from.get(runId);
		if (players != null && players.remove(player) && players.isEmpty()) {
			from.remove(runId);
		}
	}

	/** Run ID to Participants still to be told about a restart cancel, for saving. */
	public Map<UUID, Set<UUID>> pending() {
		return copy(pending);
	}

	/** Run ID to Participants still to be told about an admin cancel, for saving. */
	public Map<UUID, Set<UUID>> adminPending() {
		return copy(adminPending);
	}

	private static Map<UUID, Set<UUID>> copy(Map<UUID, Set<UUID>> map) {
		Map<UUID, Set<UUID>> copy = new HashMap<>();
		map.forEach((run, players) -> copy.put(run, Set.copyOf(players)));
		return Map.copyOf(copy);
	}
}
