package se.metacraft.winter_dungeons.core.stats;

import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.score.Rank;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One Dungeon's all-time record, for its statistics board (user, 2026-12-22): every player's Runs together. Only Runs
 * that got a rank count, so not cancelled ones, nor those that started before a restart.
 *
 * @param completed Victories
 * @param lost      Runs that ran out of time or lost every Participant
 * @param grades    how many Victories earned each rank
 * @param best      the best Victories, best first ({@link #ORDER}), at most {@link #TOP}
 */
public record DungeonStats(int completed, int lost, Map<Rank, Integer> grades, List<BestRun> best) {
	public static final int TOP = 10;
	public static final DungeonStats NONE = new DungeonStats(0, 0, Map.of(), List.of());
	/** The harder Difficulty first, then the higher score, then the quicker. */
	public static final Comparator<BestRun> ORDER = Comparator.comparing(BestRun::difficulty, Comparator.reverseOrder())
			.thenComparing(BestRun::score, Comparator.reverseOrder())
			.thenComparingLong(BestRun::ticks);

	public DungeonStats {
		grades = Map.copyOf(grades);
		best = List.copyOf(best);
	}

	/** Somebody who was in a Run, with the name they had then. */
	public record RunPlayer(UUID id, String name) {
	}

	/** A Victory on the board: its score and the time it took. */
	public record BestRun(Difficulty difficulty, double score, long ticks, List<RunPlayer> players) {
		public BestRun {
			players = List.copyOf(players);
		}

		public Rank rank() {
			return Rank.of(score);
		}
	}

	/** How many Victories earned the rank. */
	public int grade(Rank rank) {
		return grades.getOrDefault(rank, 0);
	}

	/** With one more Victory, which takes its place among the best if it is good enough. */
	public DungeonStats won(BestRun run) {
		Map<Rank, Integer> counted = new EnumMap<>(Rank.class);
		counted.putAll(grades);
		counted.merge(run.rank(), 1, Integer::sum);
		List<BestRun> ranked = new ArrayList<>(best);
		ranked.add(run);
		ranked.sort(ORDER);
		return new DungeonStats(completed + 1, lost, counted, ranked.subList(0, Math.min(TOP, ranked.size())));
	}

	/** With one more lost Run. */
	public DungeonStats lostOne() {
		return new DungeonStats(completed, lost + 1, grades, best);
	}
}
