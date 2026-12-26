package se.metacraft.winter_dungeons.core.score;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.run.EndCause;
import se.metacraft.winter_dungeons.core.util.Clock;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RunScoreTest {
	private static final long HOUR = Clock.ticks(3600);

	private static RunScore.Play play(Difficulty difficulty, EndCause cause, long elapsed, int killed, int expected,
			int deaths, int presents, Optional<RunScore.Rails> rails, Optional<List<RunScore.Puzzle>> jigsaws) {
		return new RunScore.Play(difficulty, cause, elapsed, HOUR, killed, expected, deaths, presents, 10, 0, rails, jigsaws,
				0, List.of());
	}

	private static double points(RunScore score, String label) {
		return score.lines().stream().filter(l -> l.label().equals(label)).findFirst().orElseThrow().points();
	}

	@Test
	void ranksFollowTheTable() {
		assertEquals(Rank.D, Rank.of(0));
		assertEquals(Rank.D, Rank.of(99.9));
		assertEquals(Rank.C, Rank.of(100));
		assertEquals(Rank.C, Rank.of(159.9));
		assertEquals(Rank.B, Rank.of(160));
		assertEquals(Rank.B, Rank.of(229.9));
		assertEquals(Rank.A, Rank.of(230));
		assertEquals(Rank.A, Rank.of(269.4));
		assertEquals(Rank.S, Rank.of(269.5));
		assertEquals(Rank.S, Rank.of(299.9));
		assertEquals(Rank.S_PLUS, Rank.of(300));
	}

	@Test
	void aPerfectNormalRunIs300AndPresentsComeOnTop() {
		RunScore score = RunScore.of(play(Difficulty.NORMAL, EndCause.VICTORY, HOUR / 2, 20, 20, 0, 10,
				Optional.of(new RunScore.Rails(true, 0)), Optional.of(List.of(new RunScore.Puzzle(20, 23, true)))));
		assertEquals(300, score.subtotal(), 1e-9);
		assertEquals(330, score.total());
		assertEquals(Rank.S_PLUS, score.rank());
	}

	@Test
	void timeIsFullAtHalfLeftAndInProportionBelow() {
		assertEquals(75, points(RunScore.of(play(Difficulty.NORMAL, EndCause.VICTORY, HOUR / 4, 0, 0, 0, 0,
				Optional.empty(), Optional.empty())), "Time"), 1e-9);
		// 25% left: half of 75.
		assertEquals(37.5, points(RunScore.of(play(Difficulty.NORMAL, EndCause.VICTORY, HOUR * 3 / 4, 0, 0, 0, 0,
				Optional.empty(), Optional.empty())), "Time"), 1e-9);
		assertEquals(0, points(RunScore.of(play(Difficulty.NORMAL, EndCause.DEFEATED, HOUR / 4, 0, 0, 0, 0,
				Optional.empty(), Optional.empty())), "Time"), 1e-9);
	}

	@Test
	void eachDeathTakesAFifthOfWhatIsLeft() {
		assertEquals(64, points(RunScore.of(play(Difficulty.NORMAL, EndCause.VICTORY, 0, 0, 0, 2, 0,
				Optional.empty(), Optional.empty())), "Deaths"), 1e-9);
	}

	@Test
	void oneDeathEachCostsTheSameForAnyPartySize() {
		RunScore.Player fellOnce = new RunScore.Player("Alex", 0, 1, 0, 0, 0, 0);
		RunScore score = RunScore.of(new RunScore.Play(Difficulty.NORMAL, EndCause.VICTORY, 0, HOUR, 0, 0, 4, 0, 10, 0,
				Optional.empty(), Optional.empty(), 0, List.of(fellOnce, fellOnce, fellOnce, fellOnce)));
		assertEquals(80, points(score, "Deaths"), 1e-9);
	}

	@Test
	void mobsCountTheShareKilled() {
		assertEquals(30, points(RunScore.of(play(Difficulty.NORMAL, EndCause.VICTORY, 0, 12, 20, 0, 0,
				Optional.empty(), Optional.empty())), "Mobs"), 1e-9);
	}

	@Test
	void difficultyMultipliesBeforeThePresents() {
		RunScore easy = RunScore.of(play(Difficulty.EASY, EndCause.VICTORY, HOUR / 2, 10, 10, 0, 5,
				Optional.empty(), Optional.empty()));
		assertEquals(240 + 15, easy.total());
		RunScore hard = RunScore.of(play(Difficulty.HARD, EndCause.VICTORY, HOUR / 2, 10, 10, 0, 0,
				Optional.empty(), Optional.empty()));
		assertEquals(360, hard.total());
	}

	@Test
	void puzzlesAverageRailsAndJigsaws() {
		// Rails: 5 mined = 60. Jigsaw: fewest 20, allowed 23, 23 taken = 100%; fewest 10, allowed 12, 18 taken = 50%.
		RunScore score = RunScore.of(play(Difficulty.NORMAL, EndCause.VICTORY, 0, 0, 0, 0, 0,
				Optional.of(new RunScore.Rails(true, 5)),
				Optional.of(List.of(new RunScore.Puzzle(20, 23, true), new RunScore.Puzzle(10, 18, true)))));
		assertEquals(60, points(score, "Rails"), 1e-9);
		assertEquals(56.25, points(score, "Jigsaws"), 1e-9);
		assertEquals(58.125, points(score, "Puzzles"), 1e-9);
	}

	@Test
	void leewayIsFifteenPercentRoundedUp() {
		assertEquals(17, new RunScore.Puzzle(14, 0, true).allowed());
		assertEquals(23, new RunScore.Puzzle(20, 0, true).allowed());
		assertEquals(0, new RunScore.Puzzle(10, 30, true).share());
		assertEquals(0, new RunScore.Puzzle(10, 5, false).share());
	}

	@Test
	void unreachedJigsawsAndUndoneRailsScoreNothing() {
		RunScore score = RunScore.of(play(Difficulty.NORMAL, EndCause.TIME_UP, HOUR, 0, 0, 0, 0,
				Optional.of(new RunScore.Rails(false, 0)), Optional.of(List.of())));
		assertEquals(0, points(score, "Puzzles"), 1e-9);
	}

	@Test
	void aDungeonWithoutPuzzlesGetsTheirFullPoints() {
		RunScore score = RunScore.of(play(Difficulty.NORMAL, EndCause.VICTORY, 0, 0, 0, 0, 0,
				Optional.empty(), Optional.empty()));
		assertEquals(75, points(score, "Puzzles"), 1e-9);
	}

	@Test
	void hoveringShowsEachPlayersPart() {
		RunScore score = RunScore.of(new RunScore.Play(Difficulty.NORMAL, EndCause.VICTORY, 0, HOUR, 5, 6, 1, 0, 10, 0,
				Optional.empty(), Optional.empty(), 0, List.of(new RunScore.Player("Alex", 3, 1, 0, 0, 2, 0),
						new RunScore.Player("Sam", 1, 0, 0, 0, 0, 0))));
		List<String> mobs = score.lines().stream().filter(l -> l.label().equals("Mobs")).findFirst().orElseThrow().details();
		assertEquals(List.of("5 of 6 mobs killed (83%)", "Mobs that never came out count too; the Boss and his summons don't",
				"", "Kills:", "  Alex: 3", "  Sam: 1", "  Other causes: 1"), mobs);
		List<String> deaths = score.lines().stream().filter(l -> l.label().equals("Deaths")).findFirst().orElseThrow()
				.details();
		assertEquals("  Sam: 0", deaths.get(deaths.indexOf("Deaths:") + 1));
	}

	@Test
	void eachCartResetTakesFivePointsOffTheTotal() {
		RunScore score = RunScore.of(new RunScore.Play(Difficulty.HARD, EndCause.VICTORY, HOUR / 2, HOUR, 10, 10, 0, 2, 10, 0,
				Optional.empty(), Optional.empty(), 2, List.of()));
		// 300 × 1.2 + 2 × 3 - 2 × 5
		assertEquals(356, score.total());
		assertEquals(-10, score.cartPoints(), 1e-9);
	}
}
