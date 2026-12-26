package se.metacraft.winter_dungeons.core.room;

import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import java.util.random.RandomGenerator;

/**
 * Which Variant each Room of each Dungeon uses next, and what was pasted into its Slot last (SPEC.md section 16).
 * Saved with the world. A pick is random, but not the previous Run's if there are others, and stays until a Run uses
 * it.
 */
public final class VariantPicks {
	/**
	 * Parts are {@code null} while there is nothing to remember.
	 *
	 * @param pick       for the next Run
	 * @param previous   the last Run's
	 * @param pasted     what was pasted last, and {@code pastedInto} where
	 * @param half       that paste hasn't been finished
	 */
	public record Entry(String dungeon, Room room, String pick, String previous, String pasted, BlockBox pastedInto,
			boolean half) {
	}

	private final Map<String, Entry> entries = new TreeMap<>();

	public VariantPicks() {
		this(List.of());
	}

	public VariantPicks(Collection<Entry> saved) {
		saved.forEach(entry -> entries.put(key(entry.dungeon(), entry.room()), entry));
	}

	/** Everything to be saved. */
	public List<Entry> entries() {
		return List.copyOf(entries.values());
	}

	/** The Variant for the next Run, picked now if there is none yet. Empty if no Variant is usable. */
	public Optional<String> pick(String dungeon, Room room, List<String> usable, RandomGenerator random) {
		Entry entry = entry(dungeon, room);
		String kept = entry.pick();
		if (kept == null || usable.stream().noneMatch(kept::equalsIgnoreCase)) {
			List<String> others = usable.stream().filter(v -> !v.equalsIgnoreCase(entry.previous())).toList();
			List<String> from = others.isEmpty() ? usable : others;
			String pick = from.isEmpty() ? null : from.get(random.nextInt(from.size()));
			change(dungeon, room, e -> new Entry(e.dungeon(), e.room(), pick, e.previous(), e.pasted(), e.pastedInto(),
					e.half()));
		}
		return picked(dungeon, room);
	}

	public Optional<String> picked(String dungeon, Room room) {
		return Optional.ofNullable(entry(dungeon, room).pick());
	}

	/** A Run starts with the pick. */
	public void used(String dungeon, Room room) {
		if (entry(dungeon, room).pick() != null) {
			change(dungeon, room, e -> new Entry(e.dungeon(), e.room(), null, e.pick(), e.pasted(), e.pastedInto(),
					e.half()));
		}
	}

	/** The Slot is being overwritten with this Variant. */
	public void pasting(String dungeon, Room room, String variant, BlockBox slot) {
		change(dungeon, room, e -> new Entry(e.dungeon(), e.room(), e.pick(), e.previous(), variant, slot, true));
	}

	/** The paste is finished. */
	public void pasted(String dungeon, Room room) {
		change(dungeon, room, e -> new Entry(e.dungeon(), e.room(), e.pick(), e.previous(), e.pasted(), e.pastedInto(),
				false));
	}

	/** Refuses saving a build that lies in a Slot of its Dungeon which by now holds something else. */
	public void checkNotPastedOver(String dungeon, Room room, String variant, BlockBox build) throws DungeonException {
		for (Entry entry : entries.values()) {
			if (!entry.dungeon().equalsIgnoreCase(dungeon) || entry.pastedInto() == null
					|| !entry.pastedInto().intersects(build)) {
				continue;
			}
			if (entry.half()) {
				throw new DungeonException("The " + entry.room().displayName()
						+ " Slot holds a half-pasted Variant - build this Variant elsewhere");
			}
			if (entry.room() != room || !entry.pasted().equalsIgnoreCase(variant)) {
				throw new DungeonException("The " + entry.room().displayName() + " Slot holds Variant "
						+ entry.pasted() + " - build this Variant elsewhere");
			}
		}
	}

	public void forget(String dungeon, Room room) {
		entries.remove(key(dungeon, room));
	}

	public void forget(String dungeon) {
		entries.values().removeIf(entry -> entry.dungeon().equalsIgnoreCase(dungeon));
	}

	private Entry entry(String dungeon, Room room) {
		return entries.getOrDefault(key(dungeon, room), new Entry(dungeon, room, null, null, null, null, false));
	}

	private void change(String dungeon, Room room, UnaryOperator<Entry> change) {
		entries.put(key(dungeon, room), change.apply(entry(dungeon, room)));
	}

	private static String key(String dungeon, Room room) {
		return dungeon.toLowerCase(Locale.ROOT) + "/" + room.key();
	}
}
