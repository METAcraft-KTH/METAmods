package se.metacraft.winter_dungeons.core.geometry;

/** A block position in a dimension (e.g. a Queue Zone corner). */
public record BlockLocation(String dimension, int x, int y, int z) {
	public String blockCoords() {
		return x + " " + y + " " + z;
	}
}
