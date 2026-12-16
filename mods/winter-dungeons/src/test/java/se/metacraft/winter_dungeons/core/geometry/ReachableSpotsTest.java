package se.metacraft.winter_dungeons.core.geometry;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Maps are seen from above, north up, one row per z: a digit is solid ground whose top is that high (standing there is
 * Cell(x, digit, z)), {@code #} a wall, {@code =} track bed at height 0, {@code _} a slab lying on ground of height 0,
 * {@code f} a fence on it, {@code t} a torch on it, a space an abyss.
 */
class ReachableSpotsTest {
	private static final int TOP = 20;

	private static final class GroundMap implements Ground {
		private final Map<Cell, Kind> cells = new HashMap<>();
		private final Set<Cell> bed = new HashSet<>();

		GroundMap(String... rows) {
			for (int z = 0; z < rows.length; z++) {
				for (int x = 0; x < rows[z].length(); x++) {
					column(x, z, rows[z].charAt(x));
				}
			}
		}

		private void column(int x, int z, char c) {
			int top = c == '#' ? TOP : c == ' ' ? -100 : Character.isDigit(c) ? c - '0' : 0;
			for (int y = -5; y < TOP; y++) {
				cells.put(new Cell(x, y, z), y < top ? Kind.SOLID : Kind.AIR);
			}
			Cell feet = new Cell(x, 0, z);
			switch (c) {
				case '=' -> bed.add(new Cell(x, -1, z));
				case '_' -> cells.put(feet, Kind.LOW);
				case 'f' -> cells.put(feet, Kind.BLOCKED);
				case 't' -> cells.put(feet, Kind.PASSABLE);
				default -> {
				}
			}
		}

		/** Something that isn't walked over stands there. */
		GroundMap blocked(List<Cell> at) {
			at.forEach(cell -> cells.put(cell, Kind.BLOCKED));
			return this;
		}

		@Override
		public Kind at(Cell cell) {
			return cells.getOrDefault(cell, Kind.BLOCKED);
		}

		@Override
		public boolean isTrackBed(Cell block) {
			return bed.contains(block);
		}
	}

	private static ReachableSpots from(Cell entrance, Ground ground) {
		return ReachableSpots.search(ground, entrance);
	}

	private static Cell cell(int x, int y, int z) {
		return new Cell(x, y, z);
	}

	@Test
	void everywhereOneCanWalkIsReachable() {
		ReachableSpots spots = from(cell(0, 0, 0), new GroundMap(
				"00#0",
				"#0#0"));

		assertTrue(spots.isReachable(cell(1, 0, 1)));
		assertFalse(spots.isReachable(cell(3, 0, 0)));
		assertEquals(Set.of(cell(1, 0, 0), cell(1, 0, 1)), Set.copyOf(spots.all()));
	}

	@Test
	void stepsGoUpOneAtATime() {
		ReachableSpots spots = from(cell(0, 0, 0), new GroundMap("0124"));

		assertTrue(spots.isReachable(cell(2, 2, 0)));
		assertFalse(spots.isReachable(cell(3, 4, 0)));
	}

	@Test
	void aStepUpNeedsRoomForTheHead() {
		GroundMap low = new GroundMap("012");
		low.cells.put(cell(1, 3, 0), Ground.Kind.SOLID);

		ReachableSpots spots = from(cell(0, 0, 0), low);

		assertTrue(spots.isReachable(cell(1, 1, 0)));
		assertFalse(spots.isReachable(cell(2, 2, 0)));
	}

	@Test
	void aPlaceOneCanDropIntoButNotLeaveIsNotReachable() {
		assertFalse(from(cell(0, 3, 0), new GroundMap("30")).isReachable(cell(1, 0, 0)));
	}

	@Test
	void dropsOfThreeCountIfThereIsAWayBackDropsOfFourDont() {
		// Into the pit, up the stairs to the gallery, and from its end down to the entrance again.
		assertTrue(from(cell(0, 3, 0), new GroundMap(
				"30123456",
				"66666666")).isReachable(cell(1, 0, 0)));
		assertFalse(from(cell(0, 4, 0), new GroundMap(
				"401234567",
				"777777777")).isReachable(cell(1, 0, 0)));
		// The stairs lead into this one.
		assertTrue(from(cell(0, 4, 0), new GroundMap(
				"44444",
				"0123#")).isReachable(cell(0, 0, 1)));
	}

	@Test
	void gapsAreNotJumped() {
		assertFalse(from(cell(0, 0, 0), new GroundMap("0 0")).isReachable(cell(2, 0, 0)));
	}

	@Test
	void ceilingsTooLowToStandUnderStopTheWay() {
		GroundMap low = new GroundMap("000");
		low.cells.put(cell(1, 1, 0), Ground.Kind.SOLID);

		assertFalse(from(cell(0, 0, 0), low).isReachable(cell(2, 0, 0)));
	}

	@Test
	void slabsAndTorchesAreWalkedOverButAreNoSpots() {
		ReachableSpots spots = from(cell(0, 0, 0), new GroundMap("0_t0"));

		assertTrue(spots.isReachable(cell(3, 0, 0)));
		assertEquals(List.of(cell(3, 0, 0)), spots.all());
	}

	@Test
	void fencesCantBeClimbedOver() {
		assertFalse(from(cell(0, 0, 0), new GroundMap("0f0")).isReachable(cell(2, 0, 0)));
	}

	@Test
	void theTrackBedIsWalkedOverButIsNoSpot() {
		ReachableSpots spots = from(cell(0, 0, 0), new GroundMap("0=0"));

		assertEquals(List.of(cell(2, 0, 0)), spots.all());
	}

	@Test
	void aPositionInsideTheGroundIsTakenAsStandingOnIt() {
		// On a path block or farmland somebody's feet are in the block they stand on.
		assertTrue(from(cell(0, -1, 0), new GroundMap("00")).isReachable(cell(1, 0, 0)));
	}

	@Test
	void anEntranceOneCantStandAtReachesNothing() {
		ReachableSpots spots = from(cell(0, 5, 0), new GroundMap("00"));

		assertTrue(spots.isEmpty());
		assertEquals(List.of(), spots.choose(3, 2, new Random(1)));
		assertFalse(from(cell(0, 0, 0), new GroundMap("00")).isEmpty());
	}

	private static GroundMap field(int size) {
		return new GroundMap(Collections.nCopies(size, "0".repeat(size)).toArray(new String[0]));
	}

	@Test
	void chosenSpotsAreRandomAndKeepTheirDistance() {
		ReachableSpots spots = from(cell(0, 0, 0), field(30));

		List<Cell> chosen = spots.choose(14, 6, new Random(1));

		assertEquals(14, chosen.size());
		for (Cell a : chosen) {
			for (Cell b : chosen) {
				assertTrue(a == b || a.distanceTo(b) >= 6, a + " " + b);
			}
		}
		assertNotEquals(chosen, spots.choose(14, 6, new Random(2)));
	}

	@Test
	void thereAreFewerThanAskedForIfThereIsNoMoreRoom() {
		ReachableSpots spots = from(cell(0, 0, 0), new GroundMap("0000000000"));

		for (int seed = 0; seed < 50; seed++) {
			// From x = 1 to 9, at least four apart: only 1, 5 and 9 are three.
			assertEquals(3, spots.choose(8, 4, new Random(seed)).size());
		}
	}

	@Test
	void theyCanBeCloserTogetherAndKeptOffPlaces() {
		ReachableSpots spots = from(cell(0, 0, 0), new GroundMap("0000000000"));

		for (int seed = 0; seed < 50; seed++) {
			// Eight of the nine spots, so the spacing has to give way to 1.
			List<Cell> chosen = spots.chooseAll(8, 4, at -> at.x() != 5, new Random(seed));
			assertEquals(8, chosen.size());
			assertFalse(chosen.contains(cell(5, 0, 0)));
			// Three fit with the spacing asked for, so it is kept.
			List<Cell> apart = spots.chooseAll(3, 4, at -> true, new Random(seed));
			assertEquals(3, apart.size());
			assertTrue(apart.stream().allMatch(a -> apart.stream().allMatch(b -> a == b || a.distanceTo(b) >= 4)));
		}
		assertEquals(9, spots.chooseAll(20, 4, at -> true, new Random(1)).size());
		assertEquals(List.of(), spots.chooseAll(2, 4, at -> false, new Random(1)));
	}

	@Test
	void obstaclesAreOnlyPutWhereOneCanGoAroundThem() {
		ReachableSpots spots = from(cell(0, 0, 1), new GroundMap(
				"#####00#",
				"00000000",
				"#####00#"));

		for (int seed = 0; seed < 50; seed++) {
			List<Cell> chosen = spots.chooseObstacles(3, 2, new Random(seed));
			assertFalse(chosen.isEmpty());
			// Not in the corridor, only in the hall or its dead end.
			assertTrue(chosen.stream().allMatch(at -> at.x() >= 5), chosen.toString());
		}
	}

	private static void assertNothingElseIsCutOff(Cell entrance, int count, String... rows) {
		ReachableSpots spots = from(entrance, new GroundMap(rows));
		for (int seed = 0; seed < 50; seed++) {
			List<Cell> chosen = spots.chooseObstacles(count, 2, new Random(seed));
			assertFalse(chosen.isEmpty());
			ReachableSpots left = from(entrance, new GroundMap(rows).blocked(chosen));
			assertEquals(spots.all().size() - chosen.size(), left.all().size(), chosen.toString());
		}
	}

	@Test
	void severalObstaclesTogetherDontCloseAWay() {
		// Each of the two lanes may be closed, but not both.
		assertNothingElseIsCutOff(cell(0, 0, 0), 4,
				"00000000000",
				"00000000000");
	}

	@Test
	void obstaclesDontCloseADropOrTheWayBackFromIt() {
		assertNothingElseIsCutOff(cell(0, 3, 0), 4,
				"33333333",
				"3#####22",
				"00000012");
	}

	@Test
	void aBigAreaIsSearchedQuickly() {
		ReachableSpots spots = from(cell(0, 0, 0), field(100));

		assertEquals(14, spots.chooseObstacles(14, 6, new Random(1)).size());
	}
}
