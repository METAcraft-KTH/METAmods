package se.metacraft.winter_dungeons.core.geometry;

import java.util.Locale;
import java.util.Optional;

/** A horizontal direction. */
public enum Side {
	SOUTH(0, 1), WEST(-1, 0), NORTH(0, -1), EAST(1, 0);

	private final int dx;
	private final int dz;

	Side(int dx, int dz) {
		this.dx = dx;
		this.dz = dz;
	}

	public int dx() {
		return dx;
	}

	public int dz() {
		return dz;
	}

	public Side opposite() {
		return values()[(ordinal() + 2) % 4];
	}

	/** Where somebody with this yaw looks. */
	public static Side ofYaw(float yaw) {
		return values()[Math.floorMod(Math.round(yaw / 90f), 4)];
	}

	public float yaw() {
		return 90f * ordinal();
	}

	/** What is to the right of somebody looking at something that faces this way. */
	public Side right() {
		return values()[(ordinal() + 3) % 4];
	}

	/** In Dungeon files, e.g. {@code east}. */
	public String key() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static Optional<Side> fromKey(String key) {
		for (Side side : values()) {
			if (side.key().equals(key)) {
				return Optional.of(side);
			}
		}
		return Optional.empty();
	}
}
