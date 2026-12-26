package se.metacraft.winter_dungeons.core.jigsaw;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/** Cells are counted row by row from the top left: a 4×4 board's rows begin at 0, 4, 8 and 12. */
class JigsawBoardTest {
	@ParameterizedTest
	@CsvSource({"4", "5"})
	void aFinishedBoardIsSolvedAndAtDistanceZero(int size) {
		JigsawBoard board = JigsawBoard.solved(size);

		assertTrue(board.isSolved());
		assertEquals(0, board.distance());
		assertEquals(size * size, board.tiles().size());
		assertEquals(size + 1, board.tile(size + 1));
	}

	@Test
	void onlyTilesDirectlyBesideEachOtherAreAdjacent4() {
		JigsawBoard board = JigsawBoard.solved(4);

		assertEquals(Set.of(1, 4, 6, 9), adjacentTo(board, 5));
		assertEquals(Set.of(1, 4), adjacentTo(board, 0));
		// No wrap-around: 4 begins the second row, 3 ends the first.
		assertEquals(Set.of(2, 7), adjacentTo(board, 3));
		assertEquals(Set.of(0, 5, 8), adjacentTo(board, 4));
		assertEquals(Set.of(11, 14), adjacentTo(board, 15));
	}

	@Test
	void onlyTilesDirectlyBesideEachOtherAreAdjacent5() {
		JigsawBoard board = JigsawBoard.solved(5);

		assertEquals(Set.of(7, 11, 13, 17), adjacentTo(board, 12));
		assertEquals(Set.of(3, 9), adjacentTo(board, 4));
		assertEquals(Set.of(0, 6, 10), adjacentTo(board, 5));
		assertEquals(Set.of(19, 23), adjacentTo(board, 24));
	}

	private static Set<Integer> adjacentTo(JigsawBoard board, int cell) {
		Set<Integer> adjacent = new HashSet<>();
		for (int other = 0; other < board.tiles().size(); other++) {
			if (board.areAdjacent(cell, other)) {
				adjacent.add(other);
			}
		}
		return adjacent;
	}

	@Test
	void aSwapExchangesTwoTiles() {
		JigsawBoard board = JigsawBoard.solved(4);

		board.swap(5, 9);

		assertEquals(9, board.tile(5));
		assertEquals(5, board.tile(9));
		assertFalse(board.isSolved());
		assertEquals(1, board.distance());

		board.swap(9, 5);
		assertTrue(board.isSolved());
	}

	@ParameterizedTest
	@CsvSource({"0,5", "3,4", "0,2", "0,12", "7,7", "0,-1", "15,16"})
	void nothingElseCanBeSwapped(int a, int b) {
		JigsawBoard board = JigsawBoard.solved(4);

		assertThrows(IllegalArgumentException.class, () -> board.swap(a, b));
		assertTrue(board.isSolved());
	}

	@Test
	void theDistanceIsHalfTheSumOfAllTilesWaysHomeRoundedUp() {
		JigsawBoard board = JigsawBoard.solved(4);
		// Tile 0 walks along the top row to the corner: 3 away, and tiles 1, 2 and 3 one each.
		board.swap(0, 1);
		board.swap(1, 2);
		board.swap(2, 3);

		assertEquals(List.of(1, 2, 3, 0), board.tiles().subList(0, 4));
		assertEquals(3, board.distance());
	}

	@ParameterizedTest
	@CsvSource({"4,1", "4,12", "4,16", "4,20", "4,24", "5,1", "5,20", "5,26", "5,32", "5,46"})
	void shufflingStartsExactlyAtTheDistanceAndNeverSolved(int size, int distance) {
		Set<List<Integer>> seen = new HashSet<>();
		for (int seed = 0; seed < 200; seed++) {
			JigsawBoard board = JigsawBoard.shuffled(size, distance, new Random(seed));

			assertEquals(distance, board.distance());
			assertFalse(board.isSolved());
			assertEquals(IntStream.range(0, size * size).boxed().toList(), board.tiles().stream().sorted().toList());
			seen.add(board.tiles());
		}
		assertTrue(seen.size() > (distance == 1 ? 5 : 190), "only " + seen.size() + " different boards");
	}

	@Test
	void aShuffleMustBePossible() {
		assertThrows(IllegalArgumentException.class, () -> JigsawBoard.shuffled(4, 0, new Random(1)));
		assertThrows(IllegalArgumentException.class, () -> JigsawBoard.shuffled(4, 25, new Random(1)));
		assertThrows(IllegalArgumentException.class, () -> JigsawBoard.shuffled(5, 47, new Random(1)));
	}
}
