package se.metacraft.winter_dungeons.core.stats;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DungeonStatsTest {
	private static DungeonStats.BestRun run(Difficulty difficulty, double score, long ticks) {
		return new DungeonStats.BestRun(difficulty, score, ticks, List.of());
	}

	@Test
	void bestRunsAreHarderFirstThenHigherScoreThenQuicker() {
		DungeonStats.BestRun easyTop = run(Difficulty.EASY, 300, 100);
		DungeonStats.BestRun hardSlow = run(Difficulty.HARD, 200, 900);
		DungeonStats.BestRun hardQuick = run(Difficulty.HARD, 200, 500);
		DungeonStats.BestRun hardBest = run(Difficulty.HARD, 250, 2000);
		DungeonStats stats = DungeonStats.NONE.won(easyTop).won(hardSlow).won(hardQuick).won(hardBest);
		assertEquals(List.of(hardBest, hardQuick, hardSlow, easyTop), stats.best());
	}
}
