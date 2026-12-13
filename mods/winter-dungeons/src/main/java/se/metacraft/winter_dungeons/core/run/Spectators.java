package se.metacraft.winter_dungeons.core.run;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Who each fallen Participant is spectating (SPEC.md section 4, Falling). Targets are always living
 * Participants of the spectator's Run ({@link Party#living()}), taken in Run order. Not saved: after a
 * restart or reconnect a spectator simply starts again at the first living Participant.
 */
public final class Spectators {
	private final Map<UUID, UUID> targets = new HashMap<>();

	/**
	 * The spectator's target. Keeps the current one while it is living; otherwise (first call, target fell
	 * or went offline) switches to the next living Participant after it. Empty if nobody is living.
	 */
	public Optional<UUID> target(UUID spectator, Party party) {
		UUID current = targets.get(spectator);
		if (current != null && party.living().contains(current)) {
			return Optional.of(current);
		}
		return choose(spectator, party, current);
	}

	/** Left click: the next living Participant after the current target, wrapping around. */
	public Optional<UUID> cycle(UUID spectator, Party party) {
		return choose(spectator, party, targets.get(spectator));
	}

	public void forget(UUID spectator) {
		targets.remove(spectator);
	}

	/** The first living Participant after {@code after} in Run order (from the start if {@code after} is unknown). */
	private Optional<UUID> choose(UUID spectator, Party party, UUID after) {
		List<ParticipantStatus> members = party.members();
		int start = -1;
		for (int i = 0; i < members.size(); i++) {
			if (members.get(i).id().equals(after)) {
				start = i;
			}
		}
		for (int step = 1; step <= members.size(); step++) {
			ParticipantStatus candidate = members.get(Math.floorMod(start + step, members.size()));
			if (candidate.living() && !candidate.id().equals(spectator)) {
				targets.put(spectator, candidate.id());
				return Optional.of(candidate.id());
			}
		}
		targets.remove(spectator);
		return Optional.empty();
	}
}
