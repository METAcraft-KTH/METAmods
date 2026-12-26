package se.metacraft.winter_dungeons.core.run;

import se.metacraft.winter_dungeons.core.geometry.BlockLocation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The Run journal (SPEC.md section 16): which blocks each Run changed and what was there before. Restored blocks
 * stay in it until the world has been saved with them, so a crash in between can't lose them.
 *
 * @param <B> a block (the game's, with its contents)
 */
public final class RunJournal<B> {
	/**
	 * One changed block.
	 *
	 * @param placed what the Run put there last; {@code null} = anything, whatever is there now is replaced
	 */
	public record Entry<B>(UUID run, BlockLocation at, B original, B placed) {
	}

	private final Map<BlockLocation, Entry<B>> entries = new LinkedHashMap<>();
	/** Put back, but the world hasn't been saved since. */
	private final Set<BlockLocation> restored = new HashSet<>();

	public RunJournal(Collection<Entry<B>> entries) {
		entries.forEach(entry -> this.entries.putIfAbsent(entry.at(), entry));
	}

	/** What has to be saved. */
	public List<Entry<B>> entries() {
		return List.copyOf(entries.values());
	}

	/** A Run changes a block. If one already did, what was there first still counts. */
	public void changed(UUID run, BlockLocation at, B original, B placed) {
		Entry<B> first = restored.remove(at) ? null : entries.get(at);
		entries.put(at, first == null ? new Entry<>(run, at, original, placed)
				: new Entry<>(first.run(), at, first.original(), placed));
	}

	/** The Run ended: the blocks to put back now. */
	public List<Entry<B>> endRun(UUID run) {
		return end(run::equals);
	}

	/** Server start or stop, no Run goes on: the blocks to put back now. */
	public List<Entry<B>> endAll() {
		return end(run -> true);
	}

	private List<Entry<B>> end(Predicate<UUID> runs) {
		List<Entry<B>> ended = new ArrayList<>();
		for (Entry<B> entry : entries.values()) {
			if (runs.test(entry.run()) && restored.add(entry.at())) {
				ended.add(entry);
			}
		}
		return ended;
	}

	/** The world was saved: restored blocks are forgotten. Returns whether there were any. */
	public boolean worldSaved() {
		restored.forEach(entries::remove);
		boolean any = !restored.isEmpty();
		restored.clear();
		return any;
	}
}
