package se.metacraft.winter_dungeons.mc.run;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.util.Codecs;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Active Runs in world {@code SavedData} (SPEC.md section 10): Dungeon, Run ID, difficulty, Participants,
 * start time. Runs are never resumed; this record exists so a Run left active by a stop or crash can be
 * cancelled at the next startup.
 */
public final class ActiveRunsData extends SavedData {
	public record SavedRun(String dungeon, UUID runId, Difficulty difficulty, List<UUID> participants, long startedAtMillis) {
		static final Codec<SavedRun> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("dungeon").forGetter(SavedRun::dungeon),
				UUIDUtil.CODEC.fieldOf("runId").forGetter(SavedRun::runId),
				Codecs.DIFFICULTY.fieldOf("difficulty").forGetter(SavedRun::difficulty),
				UUIDUtil.CODEC.listOf().fieldOf("participants").forGetter(SavedRun::participants),
				Codec.LONG.fieldOf("startedAt").forGetter(SavedRun::startedAtMillis)
		).apply(i, SavedRun::new));

		static SavedRun of(Run run) {
			return new SavedRun(run.dungeonName(), run.id(), run.difficulty(), run.participants(),
					run.startedAtMillis());
		}
	}

	private static final Codec<ActiveRunsData> CODEC = SavedRun.CODEC.listOf()
			.xmap(ActiveRunsData::new, data -> data.runs);

	private static final SavedDataType<ActiveRunsData> TYPE = new SavedDataType<>(
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "active_runs"),
			ActiveRunsData::new, CODEC, null);

	private final List<SavedRun> runs;

	private ActiveRunsData() {
		this(List.of());
	}

	private ActiveRunsData(List<SavedRun> runs) {
		this.runs = new ArrayList<>(runs);
	}

	public static ActiveRunsData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	public List<SavedRun> runs() {
		return List.copyOf(runs);
	}

	/** Replaces the record with the currently active Runs. */
	public void set(List<Run> active) {
		runs.clear();
		active.forEach(run -> runs.add(SavedRun.of(run)));
		setDirty();
	}
}
