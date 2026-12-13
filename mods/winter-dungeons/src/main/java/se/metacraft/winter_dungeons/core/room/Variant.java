package se.metacraft.winter_dungeons.core.room;

import se.metacraft.winter_dungeons.core.dungeon.DungeonStore;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.BoxSize;

/**
 * One of several builds of a Room (SPEC.md section 16): where the admin builds it (corners and markers, unset parts
 * {@code null}), and what was last saved of it. Only the saved part is ever pasted; its blocks are in the template
 * file ({@link DungeonStore#variantFile}).
 *
 * @param markers where they are in the build
 * @param saved   {@code null} if never saved
 */
public record Variant(String name, BlockLocation pos1, BlockLocation pos2, VariantMarkers markers, Saved saved) {

	/**
	 * @param markers counted from the build's lowest corner
	 * @param savedAt wall-clock milliseconds; tells one save from another
	 */
	public record Saved(BoxSize size, VariantMarkers markers, long savedAt) {
	}

	public static Variant named(String name) {
		return new Variant(name, null, null, VariantMarkers.NONE, null);
	}

	/** Where it is built, or {@code null} unless both corners are set in the same dimension. */
	public BlockBox build() {
		return BlockBox.of(pos1, pos2);
	}

	/** The markers of the build aren't the saved ones (any more). */
	public boolean markersChanged() {
		BlockBox build = build();
		return saved != null && build != null && !markers.relativeTo(build).equals(saved.markers());
	}

	boolean isCalled(String name) {
		return this.name.equalsIgnoreCase(name);
	}

	public Variant withPos1(BlockLocation corner) {
		return new Variant(name, corner, pos2, markers, saved);
	}

	public Variant withPos2(BlockLocation corner) {
		return new Variant(name, pos1, corner, markers, saved);
	}

	public Variant withMarkers(VariantMarkers markers) {
		return new Variant(name, pos1, pos2, markers, saved);
	}

	public Variant withSaved(Saved saved) {
		return new Variant(name, pos1, pos2, markers, saved);
	}
}
