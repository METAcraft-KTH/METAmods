package se.metacraft.endopening;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.slf4j.Logger;

import java.util.List;

/**
 * Cutting the shaft into the world and putting the ground back: the backup of what was there, keeping the area loaded while
 * it is worked on, and carving it a little each tick so the server keeps up.
 */
final class Excavation {

	private static final Logger LOGGER = LogUtils.getLogger();
	private static final Identifier BACKUP = Identifier.fromNamespaceAndPath(EndOpening.NAMESPACE, "shaft_backup");
	/** How long carving can take each tick. */
	private static final long BUDGET_NANOS = 15_000_000;

	private Excavation() {
	}

	/**
	 * Loads and keeps loaded the area round a portal, and measures the ground there for a shaft. With {@code backup}, saves
	 * what is there first, to be put back by {@link #restore}.
	 */
	static Shaft.State begin(MinecraftServer server, BlockPos portal, BoundingBox room, long seed, boolean backup) {
		var level = server.overworld();
		Chunks.around(portal, Shaft.REACH, (x, z) -> {
			level.setChunkForced(x, z, true);
			level.getChunk(x, z);
		});
		var state = Shaft.measure(level, seed, portal, room);
		if (backup) {
			var templates = server.getStructureTemplateManager();
			templates.store(
				BACKUP,
				StructureTemplate.createFromWorld(
					level, state.backupOrigin(), state.backupSize(), "SERVER", false, List.of()
				)
			);
			templates.save(BACKUP);
		}
		return state;
	}

	/** Carves as much as fits in this tick. Once it is all carved, clears the trees on the rim and lets the area unload. */
	static Shaft.State carve(MinecraftServer server, Shaft shaft, Shaft.State state) {
		var level = server.overworld();
		long deadline = System.nanoTime() + BUDGET_NANOS;
		int progress = state.progress();
		while (progress < Shaft.steps() && System.nanoTime() < deadline) {
			shaft.carveColumn(level, progress++);
		}
		var carved = state.withProgress(progress);
		if (carved.isCarved()) {
			shaft.clearTrees(level);
			Chunks.around(state.portal(), Shaft.REACH, (x, z) -> level.setChunkForced(x, z, false));
		}
		return carved;
	}

	/** Puts the ground back as it was before the shaft was first carved. */
	static void restore(MinecraftServer server, Shaft.State state) {
		var level = server.overworld();
		var origin = state.backupOrigin();
		Chunks.around(state.portal(), Shaft.REACH, (x, z) -> level.getChunk(x, z));
		server.getStructureTemplateManager().get(BACKUP).ifPresentOrElse(
				template -> template.placeInWorld(level, origin, origin, new StructurePlaceSettings().setIgnoreEntities(true).setKnownShape(true), level.getRandom(), Block.UPDATE_CLIENTS),
				() -> LOGGER.warn("The shaft at {} has no backup to put back", state.portal())
		);
		Chunks.around(state.portal(), Shaft.REACH, (x, z) -> level.setChunkForced(x, z, false));
	}
}
