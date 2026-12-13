package se.metacraft.winter_dungeons.core.room;

import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.Marker;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

/** A Variant's markers, in the order they were added. Immutable. */
public record VariantMarkers(List<Marker> all) {
	public static final VariantMarkers NONE = new VariantMarkers(List.of());

	public VariantMarkers {
		all = List.copyOf(all);
	}

	/** In order. */
	public List<Marker> of(String kind) {
		return all.stream().filter(m -> m.kind().equals(kind)).toList();
	}

	public Optional<Marker> first(String kind) {
		return all.stream().filter(m -> m.kind().equals(kind)).findFirst();
	}

	public VariantMarkers with(Marker marker) {
		List<Marker> changed = new ArrayList<>(all);
		changed.add(marker);
		return new VariantMarkers(changed);
	}

	/** Puts a marker in the place of the {@code index}th (from 0) of its kind. */
	public VariantMarkers replaced(String kind, int index, Marker marker) {
		List<Marker> changed = new ArrayList<>(all);
		changed.set(position(kind, index), marker);
		return new VariantMarkers(changed);
	}

	public VariantMarkers without(String kind, int index) {
		List<Marker> changed = new ArrayList<>(all);
		changed.remove(position(kind, index));
		return new VariantMarkers(changed);
	}

	public VariantMarkers without(String kind) {
		return new VariantMarkers(all.stream().filter(m -> !m.kind().equals(kind)).toList());
	}

	/** Changes the {@code index}th (from 0) marker of its kind, or adds it. */
	public VariantMarkers changed(String kind, int index, UnaryOperator<Marker> change) {
		List<Marker> existing = of(kind);
		if (index < existing.size()) {
			return replaced(kind, index, change.apply(existing.get(index)));
		}
		return with(change.apply(new Marker(kind, null, null, null, Map.of())));
	}

	/** @param number from 1; the later ones move up */
	public VariantMarkers withoutNumber(String kind, int number) throws DungeonException {
		if (number < 1 || number > of(kind).size()) {
			throw new DungeonException("There is no " + kind + " " + number);
		}
		return without(kind, number - 1);
	}

	private int position(String kind, int index) {
		int seen = 0;
		for (int i = 0; i < all.size(); i++) {
			if (all.get(i).kind().equals(kind) && seen++ == index) {
				return i;
			}
		}
		throw new IndexOutOfBoundsException(kind + " " + index);
	}

	/** The first marker that isn't inside the build. */
	public Optional<Marker> outside(BlockBox build) {
		return all.stream().filter(m -> !m.isInside(build)).findFirst();
	}

	/** As saved: counted from the build's lowest corner, in no dimension. */
	public VariantMarkers relativeTo(BlockBox build) {
		return new VariantMarkers(all.stream()
				.map(m -> m.moved("", -build.minX(), -build.minY(), -build.minZ())).toList());
	}

	/** Saved markers where they are in the world once pasted into this Slot. */
	VariantMarkers in(BlockBox slot) {
		return new VariantMarkers(all.stream()
				.map(m -> m.moved(slot.dimension(), slot.minX(), slot.minY(), slot.minZ())).toList());
	}
}
