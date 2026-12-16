package se.metacraft.winter_dungeons.core.dungeon;

import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.Map;
import java.util.TreeMap;

/**
 * A place an admin marked in a Variant (SPEC.md section 16): a point, a block or box (one corner may still be
 * unset), or both. What a kind means is up to its Room, e.g. {@code station}; several of one kind have an order.
 *
 * @param data anything else the Room needs, e.g. a mob type
 */
public record Marker(String kind, Point point, BlockLocation pos1, BlockLocation pos2, Map<String, String> data) {

	public Marker {
		data = Map.copyOf(data);
	}

	public static Marker point(String kind, Point point) {
		return new Marker(kind, point, null, null, Map.of());
	}

	public static Marker block(String kind, BlockLocation block) {
		return box(kind, block, block);
	}

	public static Marker box(String kind, BlockLocation pos1, BlockLocation pos2) {
		return new Marker(kind, null, pos1, pos2, Map.of());
	}

	public Marker with(String key, String value) {
		Map<String, String> changed = new TreeMap<>(data);
		changed.put(key, value);
		return new Marker(kind, point, pos1, pos2, changed);
	}

	public Marker withPos1(BlockLocation corner) {
		return new Marker(kind, point, corner, pos2, data);
	}

	public Marker withPos2(BlockLocation corner) {
		return new Marker(kind, point, pos1, corner, data);
	}

	/** For a box that also has a point, e.g. where a checkpoint sends to. */
	public Marker withPoint(Point point) {
		return new Marker(kind, point, pos1, pos2, data);
	}

	/** {@code null} for a point, or unless both corners are set in the same dimension. */
	public BlockBox box() {
		return BlockBox.of(pos1, pos2);
	}

	public boolean isInside(BlockBox build) {
		return (point == null || build.contains(point))
				&& isInside(build, pos1) && isInside(build, pos2);
	}

	private static boolean isInside(BlockBox build, BlockLocation block) {
		return block == null || build.contains(block.dimension(), block.x(), block.y(), block.z());
	}

	public Marker moved(String dimension, int dx, int dy, int dz) {
		return new Marker(kind,
				point == null ? null : new Point(dimension, point.x() + dx, point.y() + dy, point.z() + dz, point.yaw(),
						point.pitch()),
				moved(pos1, dimension, dx, dy, dz), moved(pos2, dimension, dx, dy, dz), data);
	}

	private static BlockLocation moved(BlockLocation block, String dimension, int dx, int dy, int dz) {
		return block == null ? null : new BlockLocation(dimension, block.x() + dx, block.y() + dy, block.z() + dz);
	}
}
