package se.metacraft.winter_dungeons.core.geometry;

import java.util.List;
import java.util.stream.Stream;

/**
 * An axis-aligned box of whole blocks in one dimension (Queue Zone, later Trigger boxes).
 * Both corner blocks are inside.
 */
public record BlockBox(String dimension, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

	/** The box spanned by two corners, or {@code null} if a corner is unset or they are in different dimensions. */
	public static BlockBox of(BlockLocation a, BlockLocation b) {
		if (a == null || b == null || !a.dimension().equals(b.dimension())) {
			return null;
		}
		return new BlockBox(a.dimension(),
				Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z()),
				Math.max(a.x(), b.x()), Math.max(a.y(), b.y()), Math.max(a.z(), b.z()));
	}

	/** The corner with the lowest coordinates. */
	public BlockLocation lowest() {
		return new BlockLocation(dimension, minX, minY, minZ);
	}

	public BlockLocation highest() {
		return new BlockLocation(dimension, maxX, maxY, maxZ);
	}

	/** Whether an exact position (e.g. a player's feet) is in one of the box's blocks. */
	public boolean contains(String dimension, double x, double y, double z) {
		return this.dimension.equals(dimension)
				&& within(x, minX, maxX) && within(y, minY, maxY) && within(z, minZ, maxZ);
	}

	public boolean contains(Point at) {
		return contains(at.dimension(), at.x(), at.y(), at.z());
	}

	/** Whether the boxes share a block. */
	public boolean intersects(BlockBox other) {
		return dimension.equals(other.dimension)
				&& minX <= other.maxX && maxX >= other.minX
				&& minY <= other.maxY && maxY >= other.minY
				&& minZ <= other.maxZ && maxZ >= other.minZ;
	}

	/** Whether all of the other box's blocks are in this one. */
	public boolean contains(BlockBox other) {
		return dimension.equals(other.dimension)
				&& minX <= other.minX && maxX >= other.maxX
				&& minY <= other.minY && maxY >= other.maxY
				&& minZ <= other.minZ && maxZ >= other.maxZ;
	}

	/** What is left of this box without the other's blocks: at most 6 boxes that don't overlap. */
	public List<BlockBox> without(BlockBox other) {
		if (!intersects(other)) {
			return List.of(this);
		}
		int x0 = Math.max(minX, other.minX);
		int x1 = Math.min(maxX, other.maxX);
		int y0 = Math.max(minY, other.minY);
		int y1 = Math.min(maxY, other.maxY);
		return Stream.of(
				new BlockBox(dimension, minX, minY, minZ, x0 - 1, maxY, maxZ),
				new BlockBox(dimension, x1 + 1, minY, minZ, maxX, maxY, maxZ),
				new BlockBox(dimension, x0, minY, minZ, x1, y0 - 1, maxZ),
				new BlockBox(dimension, x0, y1 + 1, minZ, x1, maxY, maxZ),
				new BlockBox(dimension, x0, y0, minZ, x1, y1, other.minZ - 1),
				new BlockBox(dimension, x0, y0, other.maxZ + 1, x1, y1, maxZ))
				.filter(b -> b.minX <= b.maxX && b.minY <= b.maxY && b.minZ <= b.maxZ).toList();
	}

	public BoxSize size() {
		return new BoxSize(maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1);
	}

	/** How many blocks are inside. */
	public long volume() {
		return (maxX - minX + 1L) * (maxY - minY + 1L) * (maxZ - minZ + 1L);
	}

	/** Straight-line distance from a position to the box (0 inside), infinite in another dimension. */
	public double distanceTo(String dimension, double x, double y, double z) {
		if (!this.dimension.equals(dimension)) {
			return Double.POSITIVE_INFINITY;
		}
		double dx = Math.max(0, Math.max(minX - x, x - (maxX + 1)));
		double dy = Math.max(0, Math.max(minY - y, y - (maxY + 1)));
		double dz = Math.max(0, Math.max(minZ - z, z - (maxZ + 1)));
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	private static boolean within(double value, int min, int max) {
		int block = (int) Math.floor(value);
		return block >= min && block <= max;
	}
}
