package se.metacraft.winter_dungeons.mc.item;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import se.metacraft.winter_dungeons.core.item.ToolAbility;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;

/**
 * Its power: one mined log fells the whole tree. A tree is logs of one kind that touch each other and somewhere leaves
 * that grew there, so houses of logs stay. Every log is broken as if the player mined it: protection, drops and wear.
 */
final class SantasElfAxe extends AbilityTool {
	/** The largest trees have fewer; it only stops whole forests that have grown together. */
	private static final int MOST_LOGS = 256;

	/** The logs being felled are mined too, and mustn't fell again. */
	private static boolean felling;

	SantasElfAxe(Properties properties) {
		super(ToolAbility.AXE, Items.NETHERITE_AXE, properties);
	}

	static void init() {
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (!felling && level instanceof ServerLevel world && player instanceof ServerPlayer feller
					&& state.is(BlockTags.LOGS) && isHolding(feller) && ToolAbilities.isActive(feller, ToolAbility.AXE)) {
				tree(world, pos, state).ifPresent(logs -> fell(feller, logs));
			}
		});
	}

	private static boolean isHolding(ServerPlayer player) {
		return player.getMainHandItem().is(DungeonItems.SANTAS_ELF_AXE);
	}

	private static void fell(ServerPlayer player, Set<BlockPos> logs) {
		felling = true;
		try {
			for (BlockPos log : logs) {
				if (!isHolding(player)) {
					return; // it broke
				}
				player.gameMode.destroyBlock(log);
			}
		} finally {
			felling = false;
		}
	}

	/** The other logs of the tree, the nearest first; empty if it isn't a tree. */
	private static Optional<Set<BlockPos>> tree(ServerLevel level, BlockPos mined, BlockState log) {
		Set<BlockPos> logs = new LinkedHashSet<>();
		Queue<BlockPos> toSearch = new ArrayDeque<>();
		toSearch.add(mined);
		boolean leaves = false;
		while (!toSearch.isEmpty()) {
			BlockPos at = toSearch.remove();
			for (BlockPos beside : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
				if (!level.isLoaded(beside)) {
					continue;
				}
				BlockState state = level.getBlockState(beside);
				leaves |= grewThere(state);
				if (state.is(log.getBlock()) && logs.size() < MOST_LOGS && !beside.equals(mined)) {
					BlockPos found = beside.immutable();
					if (logs.add(found)) {
						toSearch.add(found);
					}
				}
			}
		}
		return leaves ? Optional.of(logs) : Optional.empty();
	}

	/** Leaves nobody placed, or what a huge nether fungus has instead. */
	private static boolean grewThere(BlockState state) {
		return state.is(BlockTags.LEAVES) && !state.getValueOrElse(LeavesBlock.PERSISTENT, false)
				|| state.is(BlockTags.WART_BLOCKS) || state.is(Blocks.SHROOMLIGHT);
	}
}
