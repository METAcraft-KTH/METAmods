package se.metacraft.winter_dungeons.mc.room;

import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;

import java.util.HashMap;
import java.util.Map;

/**
 * A copy of the blocks in and around a box, for searches that take too long for the server thread: the world itself may
 * only be read there. Made on the server thread with the box's chunks loaded, then read on any thread. No block entities;
 * everything outside the box's chunk sections is air.
 */
public final class AreaSnapshot implements BlockGetter {
	private final int minY;
	private final int height;
	private final Map<SectionPos, LevelChunkSection> sections = new HashMap<>();

	public AreaSnapshot(ServerLevel level, BlockBox box) {
		minY = level.getMinY();
		height = level.getHeight();
		int lowest = Math.max(level.getMinSectionY(), SectionPos.blockToSectionCoord(box.minY()));
		int highest = Math.min(level.getMaxSectionY(), SectionPos.blockToSectionCoord(box.maxY()));
		for (ChunkPos at : AreaBuild.chunksOf(box)) {
			LevelChunk chunk = level.getChunk(at.x(), at.z());
			for (int y = lowest; y <= highest; y++) {
				LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(y));
				if (!section.hasOnlyAir()) {
					sections.put(SectionPos.of(at.x(), y, at.z()), section.copy());
				}
			}
		}
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		LevelChunkSection section = sections.get(SectionPos.of(pos));
		return section == null ? Blocks.AIR.defaultBlockState()
				: section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
	}

	@Override
	public FluidState getFluidState(BlockPos pos) {
		return getBlockState(pos).getFluidState();
	}

	@Override
	public BlockEntity getBlockEntity(BlockPos pos) {
		return null;
	}

	@Override
	public int getHeight() {
		return height;
	}

	@Override
	public int getMinY() {
		return minY;
	}
}
