package se.metacraft.winter_dungeons.core.jigsaw;

import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Side;

import java.util.Optional;

/**
 * Where a jigsaw hangs (SPEC.md section 16): the block of its bottom left tile as seen from the front, and which way it
 * faces. Tiles are one block; the board hangs at the back of its blocks, so against a wall behind them.
 * <p>
 * A lying board (the castle's, user 2026-12-11) lies on the floor of its blocks, picture up. {@code facing} is then
 * the side somebody reading it stands on: the top row is farthest from them, and the block given is the nearest row's
 * left one.
 */
public record JigsawPlace(String dimension, int x, int y, int z, Side facing, boolean lying) {
	/** How far the tiles' middle is from the back of their block. */
	public static final double DEPTH = 0.06;
	/** The tiles' front, beyond their middle. */
	private static final double HALF_THICKNESS = 1 / 32.0;

	/**
	 * A tile that is looked at.
	 *
	 * @param distance from the eyes
	 */
	public record Hit(int cell, double distance) {
	}

	/** Hanging on a wall. */
	public JigsawPlace(String dimension, int x, int y, int z, Side facing) {
		this(dimension, x, y, z, facing, false);
	}

	/** Where somebody stands with their back to the wall: at the bottom middle of the board. */
	public static JigsawPlace at(Point point, int size) {
		Side facing = Side.ofYaw(point.yaw());
		double along = point.x() * facing.right().dx() + point.z() * facing.right().dz();
		int left = (int) Math.round(along - size / 2.0);
		int x = (int) Math.floor(point.x());
		int z = (int) Math.floor(point.z());
		if (facing.right().dx() != 0) {
			x = facing.right().dx() > 0 ? left : -(left + 1);
		} else {
			z = facing.right().dz() > 0 ? left : -(left + 1);
		}
		return new JigsawPlace(point.dimension(), x, (int) Math.floor(point.y()), z, facing);
	}

	public BlockBox box(int size) {
		int far = lying ? size - 1 : 0;
		return BlockBox.of(new BlockLocation(dimension, x, y, z), new BlockLocation(dimension,
				x + (size - 1) * facing.right().dx() - far * facing.dx(), y + (lying ? 0 : size - 1),
				z + (size - 1) * facing.right().dz() - far * facing.dz()));
	}

	/** The pitch tiles are turned by: lying ones look up. */
	public float pitch() {
		return lying ? -90f : 0f;
	}

	/** The middle of a cell's tile. Cells are counted like {@link JigsawBoard}'s. */
	public Point centre(int size, int cell) {
		int column = cell % size;
		int row = cell / size;
		if (lying) {
			int away = size - 1 - row;
			return new Point(dimension, x + 0.5 + column * facing.right().dx() - away * facing.dx(), y + DEPTH,
					z + 0.5 + column * facing.right().dz() - away * facing.dz(), facing.yaw(), pitch());
		}
		double back = DEPTH - 0.5;
		return new Point(dimension, x + 0.5 + column * facing.right().dx() + back * facing.dx(), y + size - 0.5 - row,
				z + 0.5 + column * facing.right().dz() + back * facing.dz(), facing.yaw(), 0f);
	}

	/**
	 * The tile somebody looks at. Blocks in between aren't considered.
	 *
	 * @param dx the direction they look in (with {@code dy} and {@code dz}), of any length
	 */
	public Optional<Hit> hit(int size, Point eye, double dx, double dy, double dz, double reach) {
		Point corner = centre(size, 0);
		if (lying) {
			return hitLying(size, corner, eye, dx, dy, dz, reach);
		}
		double front = (eye.x() - corner.x()) * facing.dx() + (eye.z() - corner.z()) * facing.dz() - HALF_THICKNESS;
		double closing = -(dx * facing.dx() + dz * facing.dz());
		if (!eye.dimension().equals(dimension) || front < 0 || !(closing > 0)) {
			return Optional.empty();
		}
		double times = front / closing;
		double distance = times * Math.sqrt(dx * dx + dy * dy + dz * dz);
		double right = (eye.x() + times * dx - corner.x()) * facing.right().dx()
				+ (eye.z() + times * dz - corner.z()) * facing.right().dz() + 0.5;
		double down = corner.y() + 0.5 - (eye.y() + times * dy);
		if (distance > reach || right < 0 || right >= size || down < 0 || down >= size) {
			return Optional.empty();
		}
		return Optional.of(new Hit((int) down * size + (int) right, distance));
	}

	private Optional<Hit> hitLying(int size, Point corner, Point eye, double dx, double dy, double dz, double reach) {
		double above = eye.y() - corner.y() - HALF_THICKNESS;
		if (!eye.dimension().equals(dimension) || above < 0 || !(dy < 0)) {
			return Optional.empty();
		}
		double times = above / -dy;
		double distance = times * Math.sqrt(dx * dx + dy * dy + dz * dz);
		double hitX = eye.x() + times * dx - corner.x();
		double hitZ = eye.z() + times * dz - corner.z();
		double right = hitX * facing.right().dx() + hitZ * facing.right().dz() + 0.5;
		double down = hitX * facing.dx() + hitZ * facing.dz() + 0.5;
		if (distance > reach || right < 0 || right >= size || down < 0 || down >= size) {
			return Optional.empty();
		}
		return Optional.of(new Hit((int) down * size + (int) right, distance));
	}
}
