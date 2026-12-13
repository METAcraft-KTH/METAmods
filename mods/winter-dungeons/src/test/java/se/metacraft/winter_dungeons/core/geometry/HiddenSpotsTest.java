package se.metacraft.winter_dungeons.core.geometry;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Presents in the maze are hidden, not in the open (user, 2026-12-05). Maps: {@code #} wall, {@code .} floor. */
class HiddenSpotsTest {
	/** Big enough that the spots drawn from are all along the walls. */
	private static final String[] ROOM_WITH_NOOK = {
			"################",
			"#..............#",
			"#..............#",
			"#..............#",
			"#..............#",
			"#..............#",
			"#..............#",
			"#..............#",
			"#######.########",
			"#######.########",
			"################"};

	private static Ground ground(String... rows) {
		return new Ground() {
			@Override
			public Kind at(Cell cell) {
				if (cell.z() < 0 || cell.z() >= rows.length || cell.x() < 0 || cell.x() >= rows[cell.z()].length()) {
					return Kind.BLOCKED;
				}
				boolean wall = rows[cell.z()].charAt(cell.x()) == '#';
				return wall || cell.y() < 0 ? Kind.SOLID : cell.y() > 5 ? Kind.BLOCKED : Kind.AIR;
			}

			@Override
			public boolean isTrackBed(Cell block) {
				return false;
			}
		};
	}

	private static final HiddenSpots.Places EVERY_BLOCK = new HiddenSpots.Places() {
		@Override
		public Object cellOf(Cell spot) {
			return spot;
		}

		@Override
		public int bonus(Cell spot) {
			return 0;
		}
	};

	@Test
	void theNookComesFirstAndNothingLiesInTheWay() {
		Ground ground = ground(ROOM_WITH_NOOK);
		ReachableSpots spots = ReachableSpots.search(ground, new Cell(1, 0, 1));
		Cell nook = new Cell(7, 0, 9);
		Cell way = new Cell(7, 0, 8);

		assertTrue(HiddenSpots.score(ground, nook) > HiddenSpots.score(ground, new Cell(1, 0, 1)));
		assertTrue(spots.isAside(nook));
		assertFalse(spots.isAside(way), "one has to walk over it to get into the nook");
		for (int seed = 0; seed < 20; seed++) {
			List<Cell> chosen = HiddenSpots.choose(spots, ground, EVERY_BLOCK, 1, 4, at -> true, new Random(seed));
			// Drawn from the nook, corners and spots along the walls; never the open middle.
			assertEquals(1, chosen.size());
			assertTrue(HiddenSpots.score(ground, chosen.getFirst()) >= 6, chosen.toString());
			assertFalse(chosen.contains(way));
		}
	}

	@Test
	void asManyAsThereAreSpotsAndOnlyAllowedOnes() {
		Ground ground = ground(ROOM_WITH_NOOK);
		ReachableSpots spots = ReachableSpots.search(ground, new Cell(1, 0, 1));
		List<Cell> chosen = HiddenSpots.choose(spots, ground, EVERY_BLOCK, 5, 3, at -> at.x() != 7, new Random(1));
		assertEquals(5, chosen.size());
		assertTrue(chosen.stream().noneMatch(at -> at.x() == 7));
		assertTrue(chosen.stream().allMatch(spots::isAside));
	}
}
