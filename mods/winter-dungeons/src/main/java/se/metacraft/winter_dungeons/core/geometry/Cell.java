package se.metacraft.winter_dungeons.core.geometry;

/** A block position where the dimension goes without saying. */
public record Cell(int x, int y, int z) {
	/** The one beside it, {@code rise} higher (or lower). */
	public Cell beside(Side side, int rise) {
		return new Cell(x + side.dx(), y + rise, z + side.dz());
	}

	public double distanceTo(Cell other) {
		double dx = x - other.x;
		double dy = y - other.y;
		double dz = z - other.z;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}
}
