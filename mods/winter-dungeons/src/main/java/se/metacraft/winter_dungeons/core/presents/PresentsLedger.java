package se.metacraft.winter_dungeons.core.presents;

import se.metacraft.winter_dungeons.core.run.EndCause;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Every Run's presents (SPEC.md section 16), for the rewards to come: counted while the Run is active, recorded when it
 * ends, whatever the reason. Save {@link #active()} and {@link #results()} so that Runs a crash ended count too.
 */
public final class PresentsLedger {
	/** The oldest records go. */
	static final int MOST_RESULTS = 1000;

	private final Map<UUID, PresentsTally> active = new LinkedHashMap<>();
	private final List<PresentsResult> results = new ArrayList<>();

	public PresentsLedger() {
	}

	public PresentsLedger(List<PresentsTally> active, List<PresentsResult> results) {
		active.forEach(this::update);
		this.results.addAll(results);
	}

	/** How a Run stands now. */
	public void update(PresentsTally tally) {
		active.put(tally.runId(), tally);
	}

	/** Records the Run. Empty if it has no presents, or was recorded before. */
	public Optional<PresentsResult> ended(UUID runId, EndCause cause, long nowMillis) {
		PresentsTally tally = active.remove(runId);
		if (tally == null) {
			return Optional.empty();
		}
		PresentsResult result = new PresentsResult(tally, cause, nowMillis);
		results.add(result);
		if (results.size() > MOST_RESULTS) {
			results.removeFirst();
		}
		return Optional.of(result);
	}

	/** At server start: Runs are never resumed, so those still active were cancelled by the stop or crash. */
	public List<PresentsResult> cancelLeftOver(long nowMillis) {
		return List.copyOf(active.keySet()).stream()
				.flatMap(run -> ended(run, EndCause.CANCELLED, nowMillis).stream()).toList();
	}

	public List<PresentsTally> active() {
		return List.copyOf(active.values());
	}

	/** Oldest first. */
	public List<PresentsResult> results() {
		return List.copyOf(results);
	}

	/** The Dungeon's latest record. */
	public Optional<PresentsResult> last(String dungeon) {
		return results.reversed().stream().filter(r -> r.tally().dungeon().equalsIgnoreCase(dungeon)).findFirst();
	}
}
