package se.metacraft.winter_dungeons.core.rails;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.geometry.Cell;

import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Maps are seen from above, north up; a digit is a place for a rail at that height, anything else is none. */
class TrackBedTest {
	@Test
	void whatIsConnectedIsFoundOverStepsOfOneAndNothingElse() {
		Set<Cell> bed = Set.of(new Cell(0, 0, 0), new Cell(1, 1, 0), new Cell(1, 1, 1), new Cell(3, 1, 1), new Cell(1, 3, 2),
				new Cell(5, 0, 0), new Cell(5, 0, 1));

		assertEquals(Set.of(new Cell(0, 0, 0), new Cell(1, 1, 0), new Cell(1, 1, 1), new Cell(5, 0, 0), new Cell(5, 0, 1)),
				TrackBed.connected(bed::contains, List.of(new Cell(0, 0, 0), new Cell(5, 0, 1))));
	}

	private static OptionalInt way(Cell from, Cell to, String... rows) {
		Set<Cell> bed = new HashSet<>();
		for (int z = 0; z < rows.length; z++) {
			for (int x = 0; x < rows[z].length(); x++) {
				if (Character.isDigit(rows[z].charAt(x))) {
					bed.add(new Cell(x, rows[z].charAt(x) - '0', z));
				}
			}
		}
		return TrackBed.way(bed::contains, from, to);
	}

	@Test
	void theWayIsCountedInRailsLaid() {
		assertEquals(OptionalInt.of(4), way(new Cell(0, 0, 0), new Cell(4, 0, 0), "00000"));
	}

	@Test
	void itIsTheShortestOne() {
		assertEquals(OptionalInt.of(6), way(new Cell(0, 0, 0), new Cell(4, 0, 2),
				"00000",
				"0.0.0",
				"00.00"));
	}

	@Test
	void aGapOrDiagonalIsNoWay() {
		assertEquals(OptionalInt.empty(), way(new Cell(0, 0, 0), new Cell(3, 0, 0), "00.0"));
		assertEquals(OptionalInt.empty(), way(new Cell(0, 0, 0), new Cell(1, 0, 1), "0.", ".0"));
	}

	@Test
	void itClimbsAndDescendsOneAtATime() {
		assertEquals(OptionalInt.of(6), way(new Cell(0, 0, 0), new Cell(6, 0, 0), "0012210"));
		assertEquals(OptionalInt.empty(), way(new Cell(0, 0, 0), new Cell(3, 2, 0), "0022"));
	}

	@Test
	void aBendCantClimbSoTheWayMustBeStraightBelowASlope() {
		// The corner would have to bend and climb at once.
		assertEquals(OptionalInt.empty(), way(new Cell(0, 0, 0), new Cell(2, 1, 1),
				"00.",
				".01"));
		// One more straight piece before the slope makes it possible.
		assertEquals(OptionalInt.of(4), way(new Cell(0, 0, 0), new Cell(3, 1, 1),
				"00..",
				".001"));
	}

	@Test
	void aBendMayLieAtTheTopOfASlope() {
		assertEquals(OptionalInt.of(3), way(new Cell(0, 0, 0), new Cell(2, 1, 1),
				"011",
				"..1"));
	}

	@Test
	void aRailCantClimbToBothSides() {
		assertEquals(OptionalInt.empty(), way(new Cell(0, 1, 0), new Cell(2, 1, 0), "101"));
		assertEquals(OptionalInt.of(3), way(new Cell(0, 1, 0), new Cell(3, 1, 0), "1001"));
	}

	@Test
	void descendingIntoABendIsNoWayEither() {
		assertEquals(OptionalInt.empty(), way(new Cell(0, 1, 0), new Cell(1, 0, 1), "10", ".0"));
		assertEquals(OptionalInt.of(3), way(new Cell(0, 1, 0), new Cell(2, 0, 1), "100", "..0"));
	}

	@Test
	void aLongerWayIsFoundWhereTheShortestCantBeLaid() {
		// Straight up through the corner isn't possible, around it is.
		assertEquals(OptionalInt.of(5), way(new Cell(1, 0, 0), new Cell(2, 1, 2),
				"00...",
				"00...",
				"001.."));
	}
}
