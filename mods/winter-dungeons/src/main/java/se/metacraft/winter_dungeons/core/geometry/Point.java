package se.metacraft.winter_dungeons.core.geometry;

/**
 * An exact position with facing in a dimension (e.g. Start Point, Exit Point).
 * {@code dimension} is the dimension id, e.g. {@code minecraft:overworld}.
 */
public record Point(String dimension, double x, double y, double z, float yaw, float pitch) {
	/** The block this point is in, e.g. {@code 120 64 -40}. */
	public String blockCoords() {
		return (int) Math.floor(x) + " " + (int) Math.floor(y) + " " + (int) Math.floor(z);
	}
}
