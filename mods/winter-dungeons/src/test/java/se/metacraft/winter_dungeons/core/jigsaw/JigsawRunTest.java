package se.metacraft.winter_dungeons.core.jigsaw;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.bridge.BridgeSettings;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.ValleyLayout;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomsConfig;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Boards 0 to 2 are the 4×4s, 3 is the 5×5. */
class JigsawRunTest {
	private static final UUID ALEX = new UUID(0, 1);
	private static final UUID SAM = new UUID(0, 2);
	private static final int FINAL = 3;
	private static final JigsawPictures PICTURES = new JigsawPictures(List.of("tree", "snowman", "present", "star", "bell"),
			List.of("castle", "village"));

	private final BridgeSettings setup = setup(15);
	private final JigsawRun run = run(1);
	private long now = 1000;

	/** The fields above may throw. */
	JigsawRunTest() throws DungeonException {
	}

	/** Locations 10 blocks apart along x, facing south. */
	private static BridgeSettings setup(int locations) throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		for (int i = 0; i < locations; i++) {
			winter.addJigsaw(at(10 * i, 64, 0));
		}
		winter.setFinalJigsaw(at(0.5, 64, 50));
		return winter.room(Room.BRIDGE).bridge();
	}

	private static Point at(double x, double y, double z) {
		return new Point("minecraft:overworld", x, y, z, 0f, 0f);
	}

	private JigsawRun run(long seed) {
		return new JigsawRun(setup, PICTURES, new JigsawDistances(12, 20), new Random(seed));
	}

	/** A click well after the one before. */
	private JigsawRun.Click click(UUID player, int board, int cell) {
		now += 20;
		return run.click(player, board, cell, JigsawRun.Button.LEFT, now);
	}

	private JigsawBoard tiles(int board) {
		return run.boards().get(board).tiles();
	}

	/** Brings the tile that belongs on each cell there, one swap after the other, as a player would. */
	private void solve(int board) {
		int size = run.boards().get(board).size();
		for (int cell = 0; cell < size * size; cell++) {
			while (tiles(board).tile(cell) != cell) {
				int from = tiles(board).tiles().indexOf(cell);
				int to = from % size > cell % size ? from - 1 : from % size < cell % size ? from + 1 : from - size;
				assertEquals(JigsawRun.Click.SELECTED, click(ALEX, board, from));
				assertEquals(JigsawRun.Click.SWAPPED, click(ALEX, board, to));
			}
		}
	}

	// ---- what a Run gets ----

	@Test
	void threeDifferentLocationsAndFourDifferentPicturesAreChosenAtRandom() {
		Set<JigsawPlace> places = new HashSet<>();
		Set<String> pictures = new HashSet<>();
		Set<List<JigsawPlace>> orders = new HashSet<>();
		for (int seed = 0; seed < 300; seed++) {
			List<JigsawRun.Board> boards = run(seed).boards();

			assertEquals(4, boards.size());
			List<JigsawPlace> small = boards.subList(0, 3).stream().map(JigsawRun.Board::place).toList();
			assertEquals(3, new HashSet<>(small).size());
			assertTrue(setup.jigsaws().containsAll(small));
			assertEquals(4, new HashSet<>(boards.stream().map(JigsawRun.Board::picture).toList()).size());
			assertTrue(PICTURES.small().containsAll(boards.subList(0, 3).stream().map(JigsawRun.Board::picture).toList()));
			assertEquals(setup.finalJigsaw(), boards.get(FINAL).place());
			assertTrue(PICTURES.finalJigsaw().contains(boards.get(FINAL).picture()));
			places.addAll(small);
			boards.forEach(board -> pictures.add(board.picture()));
			orders.add(small);
		}
		assertEquals(15, places.size());
		assertEquals(7, pictures.size());
		assertTrue(orders.size() > 200, "only " + orders.size());
	}

	@Test
	void exactlyThreeLocationsAreEnough() throws DungeonException {
		JigsawRun few = new JigsawRun(setup(3), PICTURES, new JigsawDistances(12, 20), new Random(1));

		assertEquals(3, new HashSet<>(few.boards().subList(0, 3).stream().map(JigsawRun.Board::place).toList()).size());
	}

	@Test
	void theyStartAtTheDifficultysDistance() {
		for (Difficulty difficulty : Difficulty.values()) {
			JigsawDistances distances = RoomsConfig.defaults().jigsaws(difficulty);
			JigsawRun shuffled = new JigsawRun(setup, PICTURES, distances, new Random(5));

			assertEquals(List.of(4, 4, 4, 5), shuffled.boards().stream().map(JigsawRun.Board::size).toList());
			assertEquals(List.of(distances.small(), distances.small(), distances.small(), distances.finalJigsaw()),
					shuffled.boards().stream().map(board -> board.tiles().distance()).toList());
		}
	}

	// ---- swapping ----

	@Test
	void twoClicksOnNeighboursSwapThem() {
		int a = tiles(0).tile(5);
		int b = tiles(0).tile(6);

		assertEquals(JigsawRun.Click.SELECTED, click(ALEX, 0, 5));
		assertEquals(Map.of(ALEX, new JigsawRun.Selection(0, 5, now)), run.selections());
		assertEquals(JigsawRun.Click.SWAPPED, click(ALEX, 0, 6));

		assertEquals(b, tiles(0).tile(5));
		assertEquals(a, tiles(0).tile(6));
		assertEquals(Map.of(), run.selections());
	}

	@Test
	void clickingAnythingElseSelectsThatInstead() {
		List<Integer> before = tiles(0).tiles();
		click(ALEX, 0, 5);

		assertEquals(JigsawRun.Click.SELECTED, click(ALEX, 0, 10)); // diagonal
		assertEquals(JigsawRun.Click.SELECTED, click(ALEX, 0, 3));
		assertEquals(JigsawRun.Click.SELECTED, click(ALEX, 0, 4)); // the next row, not a neighbour
		assertEquals(JigsawRun.Click.SELECTED, click(ALEX, 1, 5)); // another board

		assertEquals(Map.of(ALEX, new JigsawRun.Selection(1, 5, now)), run.selections());
		assertEquals(before, tiles(0).tiles());
	}

	@Test
	void clickingTheSelectedTileLetsItGo() {
		click(ALEX, 0, 5);

		assertEquals(JigsawRun.Click.RELEASED, click(ALEX, 0, 5));
		assertEquals(Map.of(), run.selections());
	}

	@Test
	void aHeldButtonCountsOnce() {
		click(ALEX, 0, 5);
		for (int i = 0; i < 10; i++) {
			assertEquals(JigsawRun.Click.NONE, run.click(ALEX, 0, 5, JigsawRun.Button.RIGHT, now += 4));
		}
		for (int i = 0; i < 10; i++) {
			assertEquals(JigsawRun.Click.NONE, run.click(ALEX, 0, 5, JigsawRun.Button.LEFT, now += 1));
		}
		assertEquals(JigsawRun.Click.SWAPPED, run.click(ALEX, 0, 6, JigsawRun.Button.LEFT, now + 1));
		assertEquals(JigsawRun.Click.SELECTED, run.click(SAM, 0, 6, JigsawRun.Button.LEFT, now + 1));
	}

	@Test
	void quickLeftClicksAllCount() {
		click(ALEX, 0, 5);

		assertEquals(JigsawRun.Click.SWAPPED, run.click(ALEX, 0, 6, JigsawRun.Button.LEFT, now + 1));
		assertEquals(JigsawRun.Click.SELECTED, run.click(ALEX, 0, 6, JigsawRun.Button.LEFT, now + 4));
		assertEquals(JigsawRun.Click.SWAPPED, run.click(ALEX, 0, 7, JigsawRun.Button.LEFT, now + 5));
	}

	// ---- two players ----

	@Test
	void twoPlayersCanPlayOneBoard() {
		int a = tiles(0).tile(0);
		int b = tiles(0).tile(15);
		click(ALEX, 0, 0);
		click(SAM, 0, 15);
		assertEquals(2, run.selections().size());

		assertEquals(JigsawRun.Click.SWAPPED, click(ALEX, 0, 1));
		assertEquals(JigsawRun.Click.SWAPPED, click(SAM, 0, 14));

		assertEquals(a, tiles(0).tile(1));
		assertEquals(b, tiles(0).tile(14));
	}

	@Test
	void anothersTileCantBeUsed() {
		List<Integer> before = tiles(0).tiles();
		click(ALEX, 0, 5);
		assertEquals(JigsawRun.Click.TAKEN, click(SAM, 0, 5));
		click(SAM, 0, 6);

		assertEquals(JigsawRun.Click.TAKEN, click(SAM, 0, 5));
		assertEquals(JigsawRun.Click.TAKEN, click(ALEX, 0, 6));

		assertEquals(before, tiles(0).tiles());
		assertEquals(Map.of(ALEX, 5, SAM, 6), Map.of(ALEX, run.selections().get(ALEX).cell(), SAM,
				run.selections().get(SAM).cell()));
	}

	// ---- letting go ----

	private Point near(int board, double blocks) {
		Point tile = run.boards().get(board).place().centre(4, 5);
		return at(tile.x(), tile.y(), tile.z() + blocks);
	}

	@Test
	void aSelectionIsReleasedAfterFiveSeconds() {
		click(ALEX, 0, 5);
		Map<UUID, Point> living = Map.of(ALEX, near(0, 2));

		run.tick(living, now + 99);
		assertEquals(1, run.selections().size());
		run.tick(living, now + 100);
		assertEquals(Map.of(), run.selections());
		assertEquals(JigsawRun.Click.SELECTED, click(SAM, 0, 5));
	}

	@Test
	void aSelectionIsReleasedEightBlocksAway() {
		click(ALEX, 0, 5);

		run.tick(Map.of(ALEX, near(0, 7.9)), now);
		assertEquals(1, run.selections().size());
		run.tick(Map.of(ALEX, near(0, 8)), now);
		assertEquals(Map.of(), run.selections());

		click(ALEX, 0, 5);
		Point there = near(0, 2);
		run.tick(Map.of(ALEX, new Point("minecraft:the_nether", there.x(), there.y(), there.z(), 0f, 0f)), now);
		assertEquals(Map.of(), run.selections());
	}

	@Test
	void aSelectionIsReleasedWhenThePlayerFallsOrLeaves() {
		click(ALEX, 0, 5);
		click(SAM, 0, 10);

		run.tick(Map.of(SAM, near(0, 2)), now);

		assertEquals(Set.of(SAM), run.selections().keySet());
	}

	// ---- solving ----

	@Test
	void theFinalJigsawIsLockedUntilTheOthersAreSolved() {
		List<Integer> before = tiles(FINAL).tiles();
		assertEquals("Solve the jigsaws (0/3)", run.objective());
		for (int board = 0; board < 3; board++) {
			assertTrue(run.isLocked(FINAL));
			assertEquals(JigsawRun.Click.LOCKED, click(ALEX, FINAL, 5));
			assertEquals(board, run.solvedSmall());
			solve(board);
			assertTrue(run.boards().get(board).isSolved());
		}

		assertEquals(before, tiles(FINAL).tiles());
		assertFalse(run.isLocked(FINAL));
		assertFalse(run.isFinished());
		assertEquals("Solve the final jigsaw", run.objective());
		solve(FINAL);
		assertTrue(run.isFinished());
		assertEquals(JigsawRun.Click.NONE, click(ALEX, FINAL, 5));
	}

	@Test
	void aSolvedJigsawStaysAsItIs() {
		click(SAM, 0, 5);
		run.tick(Map.of(), now);
		solve(0);

		assertEquals(JigsawRun.Click.NONE, click(SAM, 0, 5));
		assertTrue(run.boards().get(0).isSolved());
		assertEquals("Solve the jigsaws (1/3)", run.objective());
	}

	@Test
	void solvingLetsGoOfAllItsTiles() {
		for (int cell = 0; cell < 16; cell++) {
			// All but the last swap: 0 and 1 are exchanged.
			int wanted = cell == 0 ? 1 : cell == 1 ? 0 : cell;
			while (tiles(0).tile(cell) != wanted) {
				int from = tiles(0).tiles().indexOf(wanted);
				int to = from % 4 > cell % 4 ? from - 1 : from % 4 < cell % 4 ? from + 1 : from - 4;
				click(ALEX, 0, from);
				click(ALEX, 0, to);
			}
		}
		click(SAM, 0, 3);
		click(ALEX, 0, 0);
		click(ALEX, 0, 1);

		assertTrue(run.boards().get(0).isSolved());
		assertEquals(Map.of(), run.selections());
	}

	// ---- looking ----

	@Test
	void theNearestBoardLookedAtIsFound() {
		JigsawPlace place = run.boards().get(1).place();
		Point tile = place.centre(4, 9);
		Point eye = at(tile.x() + 1, tile.y() + 1, tile.z() + 3);

		JigsawRun.Target target = run.lookedAt(eye, -1, -1, -3, 6).orElseThrow();

		assertEquals(1, target.board());
		assertEquals(9, target.cell());
		assertTrue(run.lookedAt(eye, 1, 1, 3, 6).isEmpty());
		assertTrue(run.lookedAt(eye, -1, -1, -3, 3).isEmpty());
	}

	// ---- pictures ----

	@Test
	void thereMustBeEnoughDifferentPictures() {
		assertThrows(IllegalArgumentException.class, () -> new JigsawPictures(List.of("a", "b"), List.of("c")));
		assertThrows(IllegalArgumentException.class, () -> new JigsawPictures(List.of("a", "b", "c"), List.of()));
		assertThrows(IllegalArgumentException.class, () -> new JigsawPictures(List.of("a", "b", "c"), List.of("c")));
		assertEquals(new JigsawPictures(List.of("a", "b", "c"), List.of("d")),
				JigsawPictures.fromJson("{\"4x4\": [\"a\", \"b\", \"c\"], \"5x5\": [\"d\"]}"));
	}

	@Test
	void withoutAFinalOneAllThreeAtRandomPlacesFinish() {
		List<JigsawPlace> places = setup.jigsaws();
		Set<JigsawPlace> used = new HashSet<>();
		Set<String> pictures = new HashSet<>();
		for (long seed = 0; seed < 30; seed++) {
			JigsawRun puzzles = JigsawRun.withoutFinal(places, PICTURES.small(), 3, 12, new Random(seed));
			assertEquals(3, puzzles.boards().size());
			assertEquals(3, puzzles.boards().stream().map(JigsawRun.Board::place).distinct().count());
			assertEquals(3, puzzles.boards().stream().map(JigsawRun.Board::picture).distinct().count());
			puzzles.boards().forEach(b -> {
				used.add(b.place());
				pictures.add(b.picture());
				assertEquals(4, b.size());
				assertEquals(12, b.tiles().distance());
			});
		}
		assertTrue(used.size() > 10, "places are picked at random");
		assertEquals(Set.copyOf(PICTURES.small()), pictures);
	}

	@Test
	void withoutAFinalOneNothingIsLockedAndSolvingAllFinishes() {
		JigsawRun puzzles = JigsawRun.withoutFinal(setup.jigsaws(), PICTURES.small(), 3, 12, new Random(3));
		assertFalse(puzzles.hasFinal());
		assertEquals(3, puzzles.smallCount());
		assertEquals("Solve the jigsaws (0/3)", puzzles.objective());
		for (int board = 0; board < 3; board++) {
			assertFalse(puzzles.isLocked(board));
			assertFalse(puzzles.isFinished());
			JigsawBoard tiles = puzzles.boards().get(board).tiles();
			for (int cell = 0; cell < 16; cell++) {
				while (tiles.tile(cell) != cell) {
					int from = tiles.tiles().indexOf(cell);
					int to = from % 4 > cell % 4 ? from - 1 : from % 4 < cell % 4 ? from + 1 : from - 4;
					now += 20;
					assertEquals(JigsawRun.Click.SELECTED, puzzles.click(ALEX, board, from, JigsawRun.Button.LEFT, now));
					now += 20;
					assertEquals(JigsawRun.Click.SWAPPED, puzzles.click(ALEX, board, to, JigsawRun.Button.LEFT, now));
				}
			}
			assertEquals(board + 1, puzzles.solvedSmall());
		}
		assertTrue(puzzles.isFinished());
		assertEquals("Solve the jigsaws (3/3)", puzzles.objective());
	}

	@Test
	void withoutAFinalOneTooFewPlacesOrPicturesAreRefused() {
		assertThrows(IllegalArgumentException.class,
				() -> JigsawRun.withoutFinal(setup.jigsaws().subList(0, 2), PICTURES.small(), 3, 12, new Random(1)));
		assertThrows(IllegalArgumentException.class,
				() -> JigsawRun.withoutFinal(setup.jigsaws(), List.of("tree", "star"), 3, 12, new Random(1)));
	}

	@Test
	void theCastleHasEnoughPlacesForItsPuzzles() {
		assertTrue(ValleyLayout.CASTLE_JIGSAWS.size() >= ValleyLayout.MOST_CASTLE_PUZZLES);
		int[] expected = {2, 2, 4, 6, 8, 8, 8};
		for (int players = 0; players < expected.length; players++) {
			assertEquals(expected[players], ValleyLayout.castlePuzzles(players), players + " players");
		}
		assertEquals(ValleyLayout.CASTLE_JIGSAWS.size(), Set.copyOf(ValleyLayout.CASTLE_JIGSAWS).size());
	}
}
