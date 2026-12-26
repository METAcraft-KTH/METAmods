package se.metacraft.winter_dungeons.core.jigsaw;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JigsawSolverTest {
	@Test
	void solvedBoardNeedsNoSwaps() {
		assertEquals(0, JigsawSolver.fewestSwaps(JigsawBoard.solved(4)));
	}

	@Test
	void oneSwapAway() {
		JigsawBoard board = JigsawBoard.solved(4);
		board.swap(5, 6);
		assertEquals(1, JigsawSolver.fewestSwaps(board));
	}

	@Test
	void rotatingThreeInARowTakesTwo() {
		JigsawBoard board = JigsawBoard.solved(4);
		board.swap(0, 1);
		board.swap(1, 2);
		assertEquals(2, JigsawSolver.fewestSwaps(board));
	}

	/** Swapping a tile 3 steps along a row and back costs more than the lower bound of 3 (tile 0 to cell 3, 3 back). */
	@Test
	void exchangingTwoFarTilesCostsMoreThanTheLowerBound() {
		JigsawBoard board = JigsawBoard.solved(4);
		// tiles 0 and 3 trade places: 3 + 3 steps, bound 3; really 2·3 − 1 = 5 swaps.
		board.swap(0, 1);
		board.swap(1, 2);
		board.swap(2, 3);
		board.swap(1, 2);
		board.swap(0, 1);
		assertEquals(3, board.distance());
		assertEquals(5, JigsawSolver.fewestSwaps(board));
	}

	/** The castle puzzles on Hard start 20 from solved; the answer is never below that bound. */
	@Test
	void atLeastTheDistanceOnHardBoards() {
		Random random = new Random(12);
		for (int i = 0; i < 6; i++) {
			JigsawBoard board = JigsawBoard.shuffled(4, 20, random);
			assertTrue(JigsawSolver.fewestSwaps(board) >= board.distance());
		}
	}
}
