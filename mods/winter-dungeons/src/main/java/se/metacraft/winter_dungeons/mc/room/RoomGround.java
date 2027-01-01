package se.metacraft.winter_dungeons.mc.room;

import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.geometry.Ground;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.WitherRoseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.Map;

/** A Room's blocks, as somebody walking meets them; outside the box there is nothing. All of it must be loaded, or an {@link AreaSnapshot}. */
public final class RoomGround implements Ground {
	static final TagKey<Block> TRACK_BED = TagKey.create(Registries.BLOCK,
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "track_bed"));
	private static final double LOW = 0.5;

	private final BlockGetter level;
	private final BlockBox box;
	private final Map<Cell, Kind> kinds = new HashMap<>();

	public RoomGround(BlockGetter level, BlockBox box) {
		this.level = level;
		this.box = box;
	}

	@Override
	public Kind at(Cell cell) {
		return kinds.computeIfAbsent(cell, this::look);
	}

	@Override
	public boolean isTrackBed(Cell block) {
		return isInside(block) && level.getBlockState(pos(block)).is(TRACK_BED);
	}

	public static BlockPos pos(Cell cell) {
		return new BlockPos(cell.x(), cell.y(), cell.z());
	}

	public static Cell cell(BlockPos pos) {
		return new Cell(pos.getX(), pos.getY(), pos.getZ());
	}

	private boolean isInside(Cell cell) {
		return box.contains(box.dimension(), cell.x(), cell.y(), cell.z());
	}

	private Kind look(Cell cell) {
		if (!isInside(cell)) {
			return Kind.BLOCKED;
		}
		BlockPos pos = pos(cell);
		BlockState state = level.getBlockState(pos);
		Block block = state.getBlock();
		if (state.isAir()) {
			return Kind.AIR;
		}
		if (!state.getFluidState().isEmpty() || isHarmful(state)) {
			return Kind.BLOCKED;
		}
		if (block instanceof DoorBlock door) {
			return door.type().canOpenByHand() ? Kind.PASSABLE : Kind.BLOCKED;
		}
		if (block instanceof FenceGateBlock) {
			return Kind.PASSABLE;
		}
		VoxelShape shape = state.getCollisionShape(level, pos);
		if (shape.isEmpty()) {
			return Kind.PASSABLE;
		}
		double top = shape.max(Direction.Axis.Y);
		if (top <= LOW) {
			return Kind.LOW;
		}
		return top <= 1 && isWide(shape, Direction.Axis.X) && isWide(shape, Direction.Axis.Z) ? Kind.SOLID : Kind.BLOCKED;
	}

	private static boolean isWide(VoxelShape shape, Direction.Axis axis) {
		return shape.min(axis) <= 0 && shape.max(axis) >= 1;
	}

	private static boolean isHarmful(BlockState state) {
		Block block = state.getBlock();
		return block instanceof BaseFireBlock || block instanceof CampfireBlock || block instanceof CactusBlock
				|| block instanceof MagmaBlock || block instanceof SweetBerryBushBlock || block instanceof WitherRoseBlock
				|| block instanceof PowderSnowBlock || block instanceof WebBlock || block instanceof NetherPortalBlock
				|| block instanceof EndPortalBlock;
	}
}
