package se.metacraft.endopening;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.state.BlockState;


/** The twelve frame blocks round the middle of a portal, in order clockwise from the north side, and the portal inside them. */
public class PortalFrame {

	public static final int SLOTS = 12;

	/** Each slot's offset from the middle and the way it faces, towards the middle. */
	private static final int[][] OFFSETS = {
			{-1, -2}, {0, -2}, {1, -2},
			{2, -1}, {2, 0}, {2, 1},
			{1, 2}, {0, 2}, {-1, 2},
			{-2, 1}, {-2, 0}, {-2, -1},
	};

	private final ServerLevel level;
	private final BlockPos centre;

	public PortalFrame(ServerLevel level, BlockPos centre) {
		this.level = level;
		this.centre = centre;
	}

	public BlockPos slot(int index) {
		return centre.offset(OFFSETS[index][0], 0, OFFSETS[index][1]);
	}

	/** The way the frame block in a slot faces: the block's own if it is there, else the way the frame's layout has it. */
	public Direction facingOf(int index) {
		var state = level.getBlockState(slot(index));
		return state.is(Blocks.END_PORTAL_FRAME) ? state.getValue(EndPortalFrameBlock.FACING) : facing(index);
	}

	/**
	 * The slots in the order the eyes go in: furthest from the room's steps first, the one nearest them last. Slots equally
	 * far keep their clockwise order.
	 */
	public int[] chaseOrder() {
		var stairs = stairsSide();
		int sx = stairs.getStepX() * 2, sz = stairs.getStepZ() * 2;
		return java.util.stream.IntStream.range(0, SLOTS).boxed()
				.sorted(java.util.Comparator.comparingInt((Integer i) -> {
					int dx = OFFSETS[i][0] - sx, dz = OFFSETS[i][1] - sz;
					return -(dx * dx + dz * dz);
				}))
				.mapToInt(Integer::intValue).toArray();
	}

	/**
	 * The side of the frame the room's steps come up to it on, found from the room's shape rather than its blocks, so it
	 * holds whatever builds the stronghold: walking out from each side, the steps are where the floor falls away a block at
	 * a time, where elsewhere it drops off or meets lava.
	 */
	public Direction stairsSide() {
		Direction best = Direction.NORTH;
		int bestSteps = -1;
		for (var side : Direction.Plane.HORIZONTAL) {
			int steps = gentleSteps(side);
			if (steps > bestSteps) {
				best = side;
				bestSteps = steps;
			}
		}
		return best;
	}

	/** How many columns out from a side of the frame the floor keeps stepping down no more than a block at a time. */
	private int gentleSteps(Direction side) {
		double previous = centre.getY() + 13 / 16.0;
		int steps = 0;
		for (int distance = 3; distance <= 9; distance++) {
			double top = floorTop(centre.relative(side, distance), previous);
			if (Double.isNaN(top) || previous - top > 1.01 || top - previous > 0.6) break;
			steps++;
			previous = top;
		}
		return steps;
	}

	/** The top of what can be stood on in a column, from a little over a height down to a few blocks under it. */
	private double floorTop(BlockPos column, double from) {
		for (int y = (int) Math.floor(from + 0.6); y >= (int) Math.floor(from) - 4; y--) {
			var pos = new BlockPos(column.getX(), y, column.getZ());
			var state = level.getBlockState(pos);
			if (!state.getFluidState().isEmpty()) return Double.NaN;
			var shape = state.getCollisionShape(level, pos);
			if (!shape.isEmpty()) return y + shape.max(Direction.Axis.Y);
		}
		return Double.NaN;
	}

	private Direction facing(int index) {
		int[] offset = OFFSETS[index];
		return Math.abs(offset[0]) == 2
				? (offset[0] > 0 ? Direction.WEST : Direction.EAST)
				: (offset[1] > 0 ? Direction.NORTH : Direction.SOUTH);
	}

	public boolean isLoaded() {
		return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(centre.getX()), SectionPos.blockToSectionCoord(centre.getZ())) != null;
	}

	/** Loads the chunks the frame is in, and waits for them. */
	public void load() {
		Chunks.around(centre, 3, (x, z) -> level.getChunk(x, z));
	}

	/** Keeps the chunks the frame is in loaded, so it can be changed with nobody near. */
	public void setForced(boolean forced) {
		Chunks.around(centre, 3, (x, z) -> level.setChunkForced(x, z, forced));
	}

	private boolean hasEye(int index) {
		var state = level.getBlockState(slot(index));
		return state.is(Blocks.END_PORTAL_FRAME) && state.getValue(EndPortalFrameBlock.HAS_EYE);
	}

	/** Puts an eye in the slot, with a frame block if it was missing. Returns whether the slot was empty. */
	public boolean fill(int index) {
		if (hasEye(index)) return false;
		var pos = slot(index);
		BlockState state = level.getBlockState(pos);
		if (!state.is(Blocks.END_PORTAL_FRAME)) {
			state = Blocks.END_PORTAL_FRAME.defaultBlockState().setValue(EndPortalFrameBlock.FACING, facing(index));
		}
		level.setBlock(pos, state.setValue(EndPortalFrameBlock.HAS_EYE, true), 3);
		return true;
	}

	/** Takes every eye out, so the event fills an empty frame whatever the stronghold came with. */
	public void emptyAll() {
		for (int i = 0; i < SLOTS; i++) {
			empty(i);
		}
	}

	public void empty(int index) {
		var pos = slot(index);
		var state = level.getBlockState(pos);
		if (state.is(Blocks.END_PORTAL_FRAME)) {
			level.setBlock(pos, state.setValue(EndPortalFrameBlock.HAS_EYE, false), 3);
		}
	}

	public void setPortal(boolean lit) {
		var state = lit ? Blocks.END_PORTAL.defaultBlockState() : Blocks.AIR.defaultBlockState();
		for (int x = -1; x <= 1; x++) {
			for (int z = -1; z <= 1; z++) {
				var pos = centre.offset(x, 0, z);
				if (lit || level.getBlockState(pos).is(Blocks.END_PORTAL)) {
					level.setBlock(pos, state, 2);
				}
			}
		}
	}
}
