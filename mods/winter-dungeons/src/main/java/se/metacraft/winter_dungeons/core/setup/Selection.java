package se.metacraft.winter_dungeons.core.setup;

import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;

import java.util.Locale;
import java.util.Optional;

/** The box an admin is selecting with the selector tool (SPEC.md section 17). Not saved. Immutable. */
public record Selection(Optional<BlockLocation> pos1, Optional<BlockLocation> pos2) {
	public static final Selection NONE = new Selection(Optional.empty(), Optional.empty());
	private static final int MOST_STEPS = 1000;

	/** Which way a selection is made bigger. */
	public enum Direction {
		UP(0, 1, 0), DOWN(0, -1, 0), NORTH(0, 0, -1), SOUTH(0, 0, 1), WEST(-1, 0, 0), EAST(1, 0, 0);

		private final int dx;
		private final int dy;
		private final int dz;

		Direction(int dx, int dy, int dz) {
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
		}

		/** In commands. */
		public String key() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	public Selection withPos1(BlockLocation corner) {
		return new Selection(Optional.of(corner), pos2);
	}

	public Selection withPos2(BlockLocation corner) {
		return new Selection(pos1, Optional.of(corner));
	}

	/** Empty unless both corners are set in the same dimension. */
	public Optional<BlockBox> box() {
		return Optional.ofNullable(BlockBox.of(pos1.orElse(null), pos2.orElse(null)));
	}

	/** @throws DungeonException if nothing is selected */
	public BlockBox requireBox() throws DungeonException {
		return box().orElseThrow(() -> new DungeonException(pos1.isPresent() && pos2.isPresent()
				? "Your two positions are in different dimensions"
				: "Select two blocks first: /dungeon selector, then left-click one block and right-click another"));
	}

	/** Moves one face of the box outwards; a negative number of blocks moves it inwards. */
	public Selection expand(Direction to, int blocks) throws DungeonException {
		BlockBox box = requireBox();
		if (Math.abs(blocks) > MOST_STEPS) {
			throw new DungeonException("At most " + MOST_STEPS + " blocks at once");
		}
		BlockLocation lowest = new BlockLocation(box.dimension(), box.minX() + Math.min(0, to.dx) * blocks,
				box.minY() + Math.min(0, to.dy) * blocks, box.minZ() + Math.min(0, to.dz) * blocks);
		BlockLocation highest = new BlockLocation(box.dimension(), box.maxX() + Math.max(0, to.dx) * blocks,
				box.maxY() + Math.max(0, to.dy) * blocks, box.maxZ() + Math.max(0, to.dz) * blocks);
		if (lowest.x() > highest.x() || lowest.y() > highest.y() || lowest.z() > highest.z()) {
			throw new DungeonException("The selection isn't that big");
		}
		return new Selection(Optional.of(lowest), Optional.of(highest));
	}

	/** {@code 13 × 14 × 2 (364 blocks)}, or which corner is still missing. */
	public String describe() {
		if (box().isPresent()) {
			return box().get().size() + " (" + box().get().volume() + " blocks)";
		}
		if (pos1.isPresent() && pos2.isPresent()) {
			return "in two dimensions";
		}
		return pos1.isPresent() ? "right-click for pos2" : pos2.isPresent() ? "left-click for pos1"
				: "left-click for pos1, right-click for pos2";
	}
}
