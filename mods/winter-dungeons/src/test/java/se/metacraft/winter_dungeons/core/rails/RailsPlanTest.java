package se.metacraft.winter_dungeons.core.rails;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RailsPlanTest {
	private static final RailsConfig CONFIG = RailsConfig.defaults();

	@Test
	void fuelPerLegIsItsWayAndSomeMoreDependingOnTheDifficulty() {
		assertEquals(List.of(11, 22, 5), RailsPlan.fuel(List.of(10, 20, 4), CONFIG.fuel(Difficulty.EASY)));
		assertEquals(List.of(11, 21, 5), RailsPlan.fuel(List.of(10, 20, 4), CONFIG.fuel(Difficulty.NORMAL)));
		assertEquals(List.of(10, 20, 4), RailsPlan.fuel(List.of(10, 20, 4), CONFIG.fuel(Difficulty.HARD)));
	}

	@Test
	void aRoundResultIsNotRoundedUp() {
		for (int way = 20; way <= 400; way += 20) {
			assertEquals(List.of(way / 20 * 23), RailsPlan.fuel(List.of(way), 1.15));
		}
	}

	@Test
	void thereAreMoreRailsThanTheWholeWayNeeds() {
		assertEquals(65, RailsPlan.rails(List.of(10, 20, 20), CONFIG.rails()));
		assertEquals(2, RailsPlan.rails(List.of(1), CONFIG.rails()));
	}

	@Test
	void railsAreSharedOutEvenly() {
		assertEquals(List.of(17, 16, 16, 16), RailsPlan.share(65, 4));
		assertEquals(List.of(65), RailsPlan.share(65, 1));
		assertEquals(List.of(1, 1, 1), RailsPlan.share(3, 8));
	}

	/** Start 0, stations 1-3 in a row towards the gate (4); every way the distance along the row. */
	private static int[][] row(int... at) {
		int[][] ways = new int[at.length][at.length];
		for (int i = 0; i < at.length; i++) {
			for (int j = 0; j < at.length; j++) {
				ways[i][j] = Math.abs(at[i] - at[j]);
			}
		}
		return ways;
	}

	@Test
	void eachStopReachesItsTwoNearestStopsNearerTheGate() {
		// Positions along the way: start 0, stations 10, 20, 30, gate 40.
		RailsPlan.Routes routes = RailsPlan.routes(row(0, 10, 20, 30, 40), 1.0, 1.0);
		assertEquals(List.of(20, 20, 20, 10), routes.fuel());
		assertTrue(routes.reachesGate());
	}

	@Test
	void railsLieBetweenTheShortestAndTheLongestWay() {
		// Shortest way through is 40; the longest of choices also 40 on a straight row.
		assertEquals(40, RailsPlan.routes(row(0, 10, 20, 30, 40), 1.0, 1.0).rails());
		// A station off to the side: 0 -> side (way 15) -> gate (way 15) is a choice, as is straight on (way 20).
		int[][] ways = {{0, 15, 20}, {15, 0, 15}, {20, 15, 0}};
		RailsPlan.Routes routes = RailsPlan.routes(ways, 1.0, 1.0);
		assertEquals(List.of(20, 15), routes.fuel());
		assertEquals((20 + 30) / 2, routes.rails());
	}

	@Test
	void noWayToTheGate() {
		int[][] ways = {{0, 5, -1}, {5, 0, -1}, {-1, -1, 0}};
		assertFalse(RailsPlan.routes(ways, 1.0, 1.0).reachesGate());
	}
}
