package se.metacraft.winter_dungeons.core.bridge;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.geometry.Walk;

import static org.junit.jupiter.api.Assertions.*;

class BridgeThrowTest {
	private static final BridgeConfig CONFIG = BridgeConfig.defaults();
	/** Sideways, at vanilla walking speed (4.317 blocks per second). */
	private static final Walk WALKING = new Walk(0.216, 0);

	/** Flies like the game's snowball: moves, then loses gravity. Returns where it is after its flight time. */
	private static double[] fly(BridgeThrow thrown) {
		double[] at = {0, 0, 0};
		double vy = thrown.y();
		for (int i = 0; i < thrown.ticks(); i++) {
			at[0] += thrown.x();
			at[1] += vy;
			at[2] += thrown.z();
			vy -= 0.012;
		}
		return at;
	}

	@Test
	void itHitsSomebodyStandingAnywhereInReach() {
		for (double distance : new double[] {3, 20, 45}) {
			assertArrayEquals(new double[] {0, -6, distance}, fly(BridgeThrow.at(CONFIG, 0, -6, distance, Walk.STANDING, 0)), 1e-6);
		}
	}

	@Test
	void itIsFastAndFlat() {
		BridgeThrow thrown = BridgeThrow.at(CONFIG, 0, 0, 45, Walk.STANDING, 0);

		assertTrue(thrown.ticks() <= 30, "took " + thrown.ticks());
		double highest = 0;
		double y = 0;
		double vy = thrown.y();
		for (int i = 0; i < thrown.ticks(); i++) {
			y += vy;
			vy -= 0.012;
			highest = Math.max(highest, y);
		}
		assertTrue(highest < 1.5, "rises " + highest);
	}

	@Test
	void itMeetsSomebodyWhoKeepsWalking() {
		for (double distance : new double[] {10, 30, 45}) {
			BridgeThrow thrown = BridgeThrow.at(CONFIG, 0, 0, distance, WALKING, 0);

			double[] hit = fly(thrown);
			assertEquals(0.216 * thrown.ticks(), hit[0], 0.15);
			assertEquals(distance, hit[2], 1e-6);
		}
	}

	@Test
	void errorIsSidewaysGrowsWithTheDistanceAndIsLimited() {
		assertEquals(0.2, fly(BridgeThrow.at(CONFIG, 0, 0, 10, Walk.STANDING, 1))[0], 0.01);
		assertEquals(-0.2, fly(BridgeThrow.at(CONFIG, 0, 0, 10, Walk.STANDING, -1))[0], 0.01);
		assertEquals(0.5, fly(BridgeThrow.at(CONFIG, 0, 0, 45, Walk.STANDING, 1))[0], 0.01);
		assertEquals(45, fly(BridgeThrow.at(CONFIG, 0, 0, 45, Walk.STANDING, 1))[2], 1e-6);
	}

	@Test
	void aThrowLastsWellBeyondItsReach() {
		assertEquals(26, CONFIG.mostTicks());
	}

	@Test
	void biggerPartiesAreThrownAtMoreOften() {
		assertEquals(200, CONFIG.barrageTicks(0.6));
		assertEquals(150, CONFIG.barrageTicks(0.8));
		assertEquals(120, CONFIG.barrageTicks(1.0));
		assertEquals(92, CONFIG.barrageTicks(1.3));
		assertEquals(75, CONFIG.barrageTicks(1.6));
		assertEquals(63, CONFIG.barrageTicks(1.9));
		assertEquals(60, CONFIG.barrageTicks(5), "not faster than the animation");
	}
}
