package se.metacraft.winter_dungeons.mc.stats;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.run.EndCause;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.score.Rank;
import se.metacraft.winter_dungeons.core.score.RunScore;
import se.metacraft.winter_dungeons.core.stats.DungeonStats;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.util.Codecs;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * World {@code SavedData} ({@code data/dungeons/stats.dat}): each Dungeon's all-time {@link DungeonStats} and where its
 * statistics board stands. Keyed by the Dungeon's name in lower case.
 */
public final class StatsData extends SavedData {
	private static final Codec<Rank> RANK = Codec.STRING.comapFlatMap(
			name -> Arrays.stream(Rank.values()).filter(r -> r.name().equals(name)).findFirst()
					.map(DataResult::success).orElseGet(() -> DataResult.error(() -> "Unknown rank " + name)),
			Rank::name);

	private static final Codec<DungeonStats.RunPlayer> RUN_PLAYER = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(DungeonStats.RunPlayer::id),
			Codec.STRING.fieldOf("name").forGetter(DungeonStats.RunPlayer::name)
	).apply(i, DungeonStats.RunPlayer::new));

	private static final Codec<DungeonStats.BestRun> BEST_RUN = RecordCodecBuilder.create(i -> i.group(
			Codecs.DIFFICULTY.fieldOf("difficulty").forGetter(DungeonStats.BestRun::difficulty),
			Codec.DOUBLE.fieldOf("score").forGetter(DungeonStats.BestRun::score),
			Codec.LONG.fieldOf("ticks").forGetter(DungeonStats.BestRun::ticks),
			RUN_PLAYER.listOf().fieldOf("players").forGetter(DungeonStats.BestRun::players)
	).apply(i, DungeonStats.BestRun::new));

	private static final Codec<DungeonStats> DUNGEON_STATS = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("completed").forGetter(DungeonStats::completed),
			Codec.INT.fieldOf("lost").forGetter(DungeonStats::lost),
			Codec.unboundedMap(RANK, Codec.INT).fieldOf("grades").forGetter(DungeonStats::grades),
			BEST_RUN.listOf().fieldOf("best").forGetter(DungeonStats::best)
	).apply(i, DungeonStats::new));

	public static final Codec<StatsData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.unboundedMap(Codec.STRING, DUNGEON_STATS).fieldOf("stats").forGetter(d -> d.stats),
			Codec.unboundedMap(Codec.STRING, Codecs.POINT).fieldOf("boards").forGetter(d -> d.boards)
	).apply(i, StatsData::new));

	private static final SavedDataType<StatsData> TYPE = new SavedDataType<>(
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "stats"),
			() -> new StatsData(Map.of(), Map.of()), CODEC, null);

	private final Map<String, DungeonStats> stats;
	private final Map<String, Point> boards;

	private StatsData(Map<String, DungeonStats> stats, Map<String, Point> boards) {
		this.stats = new HashMap<>(stats);
		this.boards = new HashMap<>(boards);
	}

	static StatsData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	/** A Run got its rank: a Victory or a loss for its Dungeon's record. */
	public static void ranked(MinecraftServer server, Run run, EndCause cause, long elapsedTicks, RunScore score,
			Map<UUID, String> names) {
		StatsData data = get(server);
		String key = key(run.dungeonName());
		DungeonStats before = data.stats(key);
		DungeonStats after = switch (cause) {
			case VICTORY -> before.won(new DungeonStats.BestRun(run.difficulty(), score.total(), elapsedTicks,
					run.participants().stream().map(id -> new DungeonStats.RunPlayer(id, names.getOrDefault(id, "?")))
							.toList()));
			case TIME_UP, DEFEATED -> before.lostOne();
			case CANCELLED -> before;
		};
		if (after != before) {
			data.stats.put(key, after);
			data.setDirty();
		}
	}

	DungeonStats stats(String dungeonName) {
		return stats.getOrDefault(key(dungeonName), DungeonStats.NONE);
	}

	Map<String, Point> boards() {
		return Map.copyOf(boards);
	}

	/** Returns where it stood before, if it was placed already. */
	Optional<Point> placeBoard(String dungeonName, Point at) {
		Optional<Point> old = Optional.ofNullable(boards.put(key(dungeonName), at));
		setDirty();
		return old;
	}

	Optional<Point> removeBoard(String dungeonName) {
		Optional<Point> old = Optional.ofNullable(boards.remove(key(dungeonName)));
		setDirty();
		return old;
	}

	static String key(String dungeonName) {
		return dungeonName.toLowerCase(Locale.ROOT);
	}
}
