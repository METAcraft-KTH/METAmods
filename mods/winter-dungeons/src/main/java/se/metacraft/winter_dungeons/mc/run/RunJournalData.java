package se.metacraft.winter_dungeons.mc.run;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.run.RunJournal;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.TagValueInput;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The Run journal (SPEC.md section 16, rules in {@link RunJournal}) in the world: every block a Run changes goes
 * through {@link #set} (or {@link #record} just before something else changes it) and is put back when the Run ends,
 * the server stops, or at the next start after a crash. World {@code SavedData}
 * ({@code data/dungeons/run_journal.dat}), written to disk in the tick of the change, so it is never older than the
 * chunks.
 */
public final class RunJournalData extends SavedData {
	/** Only the block itself changes: neighbours neither update nor pop off, nothing drops, no contents spill. */
	public static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS;

	/** A block with its block entity's data, if it has one. */
	record Snapshot(BlockState state, Optional<CompoundTag> contents) {
		static Snapshot of(ServerLevel level, BlockPos pos) {
			BlockEntity entity = level.getBlockEntity(pos);
			return new Snapshot(level.getBlockState(pos), Optional.ofNullable(entity)
					.map(e -> e.saveWithFullMetadata(level.registryAccess())));
		}
	}

	private static final Codec<RunJournal.Entry<Snapshot>> ENTRY = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("run").forGetter(RunJournal.Entry::run),
			Codec.STRING.fieldOf("dimension").forGetter(e -> e.at().dimension()),
			BlockPos.CODEC.fieldOf("pos").forGetter(e -> pos(e.at())),
			BlockState.CODEC.fieldOf("state").forGetter(e -> e.original().state()),
			CompoundTag.CODEC.optionalFieldOf("contents").forGetter(e -> e.original().contents()),
			BlockState.CODEC.optionalFieldOf("placed").forGetter(e -> Optional.ofNullable(e.placed()).map(Snapshot::state))
	).apply(i, (run, dimension, pos, state, contents, placed) -> new RunJournal.Entry<>(run,
			new BlockLocation(dimension, pos.getX(), pos.getY(), pos.getZ()), new Snapshot(state, contents),
			placed.map(p -> new Snapshot(p, Optional.empty())).orElse(null))));

	private static final Codec<RunJournalData> CODEC = ENTRY.listOf()
			.xmap(RunJournalData::new, data -> data.journal.entries());

	private static final SavedDataType<RunJournalData> TYPE = new SavedDataType<>(
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "run_journal"), RunJournalData::new, CODEC, null);

	private final RunJournal<Snapshot> journal;
	/** Changed since it was last written to disk. */
	private boolean unwritten;

	private RunJournalData() {
		this(List.of());
	}

	private RunJournalData(List<RunJournal.Entry<Snapshot>> entries) {
		this.journal = new RunJournal<>(entries);
	}

	public static RunJournalData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	/** Changes a block for this Run. Returns whether it was any different. */
	public boolean set(ServerLevel level, BlockPos pos, BlockState state, UUID run) {
		if (level.getBlockState(pos).equals(state)) {
			return false;
		}
		remember(run, level, pos, Snapshot.of(level, pos), new Snapshot(state, Optional.empty()));
		level.setBlock(pos, state, QUIET);
		return true;
	}

	/**
	 * Call before this Run changes a block by other means (placing a template, filling a chest, ...). At its end the
	 * block goes back whatever is there.
	 */
	public void record(ServerLevel level, BlockPos pos, UUID run) {
		remember(run, level, pos, Snapshot.of(level, pos), null);
	}

	private void remember(UUID run, ServerLevel level, BlockPos pos, Snapshot original, Snapshot placed) {
		journal.changed(run, new BlockLocation(RunController.dimensionOf(level), pos.getX(), pos.getY(), pos.getZ()),
				original, placed);
		changed();
	}

	private void changed() {
		setDirty();
		unwritten = true;
	}

	/** Puts one Run's blocks back. */
	public void restore(MinecraftServer server, UUID run) {
		restore(server, journal.endRun(run));
	}

	/** At server start and stop: no Run continues, so everything goes back. */
	public void restoreAll(MinecraftServer server) {
		restore(server, journal.endAll());
	}

	private void restore(MinecraftServer server, List<RunJournal.Entry<Snapshot>> ended) {
		int restored = 0;
		for (RunJournal.Entry<Snapshot> entry : ended) {
			ServerLevel level = RunController.level(server, entry.at().dimension());
			if (level != null && restore(level, pos(entry.at()), entry.original(), entry.placed())) {
				restored++;
			}
		}
		if (!ended.isEmpty()) {
			changed();
			DungeonsMod.LOGGER.info("Run journal: {} of {} block(s) put back", restored, ended.size());
		}
	}

	private static boolean restore(ServerLevel level, BlockPos pos, Snapshot original, Snapshot placed) {
		BlockState now = level.getBlockState(pos);
		if (now.equals(original.state()) && original.contents().isEmpty()) {
			return false; // a crash before the change was saved
		}
		// Something solid that the Run didn't put there (an admin built on) stays; water that flowed in doesn't.
		if (placed != null && !now.is(placed.state().getBlock()) && !now.canBeReplaced()) {
			return false;
		}
		level.setBlock(pos, original.state(), QUIET);
		original.contents().ifPresent(contents -> {
			BlockEntity entity = level.getBlockEntity(pos);
			if (entity != null) {
				entity.loadWithComponents(
						TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), contents));
				entity.setChanged();
				level.sendBlockUpdated(pos, original.state(), original.state(), Block.UPDATE_CLIENTS);
			}
		});
		return true;
	}

	/** Takes over blocks an older version of the mod recorded (Krampus only, {@link SmashedBlocks}). */
	public void takeOverSmashedBlocks(MinecraftServer server) {
		for (SmashedBlocks.Smashed block : SmashedBlocks.leftOver(server)) {
			journal.changed(block.run(), new BlockLocation(block.dimension(), block.pos().getX(), block.pos().getY(),
					block.pos().getZ()), new Snapshot(block.state(), Optional.empty()),
					new Snapshot(Blocks.AIR.defaultBlockState(), Optional.empty()));
			changed();
		}
	}

	/** Writes changes to disk straight away: after a crash the journal has to know them. Call every tick. */
	public void flush(MinecraftServer server) {
		if (unwritten) {
			unwritten = false;
			server.getDataStorage().scheduleSave();
		}
	}

	/** {@code ServerLifecycleEvents.AFTER_SAVE}: restored blocks are safely in their chunks now. */
	public static void afterSave(MinecraftServer server, boolean flush, boolean force) {
		if (!force) {
			for (ServerLevel level : server.getAllLevels()) {
				if (level.noSave()) {
					return; // save-off: nothing was written
				}
			}
		}
		RunJournalData data = get(server);
		if (data.journal.worldSaved()) {
			data.changed();
			SmashedBlocks.forget(server);
			data.flush(server);
		}
	}

	private static BlockPos pos(BlockLocation at) {
		return new BlockPos(at.x(), at.y(), at.z());
	}
}
