package se.metacraft.winter_dungeons.core.geometry;

/**
 * Quarter turns clockwise, seen from above (north to east), of something {@code sizeX × sizeZ} that keeps its lowest
 * corner where it is. Positions count from that corner.
 */
public record Turn(int quarters) {
	public static final Turn NONE = new Turn(0);

	public Turn {
		quarters = Math.floorMod(quarters, 4);
	}

	/** The turn that takes {@code from} to {@code to}. */
	public static Turn between(Side from, Side to) {
		return new Turn(to.ordinal() - from.ordinal());
	}

	/** {@link Side}'s order goes clockwise. */
	public Side apply(Side side) {
		return Side.values()[(side.ordinal() + quarters) % 4];
	}

	public int sizeX(int sizeX, int sizeZ) {
		return quarters % 2 == 0 ? sizeX : sizeZ;
	}

	public int sizeZ(int sizeX, int sizeZ) {
		return quarters % 2 == 0 ? sizeZ : sizeX;
	}

	public int x(int x, int z, int sizeX, int sizeZ) {
		return switch (quarters) {
			case 1 -> sizeZ - 1 - z;
			case 2 -> sizeX - 1 - x;
			case 3 -> z;
			default -> x;
		};
	}

	public int z(int x, int z, int sizeX, int sizeZ) {
		return switch (quarters) {
			case 1 -> x;
			case 2 -> sizeZ - 1 - z;
			case 3 -> sizeX - 1 - x;
			default -> z;
		};
	}

	/** Where a turned position was before the turn: x. Sizes are those before the turn. */
	public int backX(int x, int z, int sizeX, int sizeZ) {
		return switch (quarters) {
			case 1 -> z;
			case 2 -> sizeX - 1 - x;
			case 3 -> sizeX - 1 - z;
			default -> x;
		};
	}

	public int backZ(int x, int z, int sizeX, int sizeZ) {
		return switch (quarters) {
			case 1 -> sizeZ - 1 - x;
			case 2 -> sizeZ - 1 - z;
			case 3 -> x;
			default -> z;
		};
	}
}
