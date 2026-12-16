package se.metacraft.winter_dungeons.core.geometry;

/** A box's size in blocks, shown as {@code 60 × 20 × 60}. */
public record BoxSize(int x, int y, int z) {
	@Override
	public String toString() {
		return x + " × " + y + " × " + z;
	}
}
