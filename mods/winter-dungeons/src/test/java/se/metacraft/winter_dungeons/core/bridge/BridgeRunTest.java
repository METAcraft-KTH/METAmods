package se.metacraft.winter_dungeons.core.bridge;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Walk;
import se.metacraft.winter_dungeons.core.room.Room;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** The bridge of {@link BridgeSetupTest#setParts}: x 0 to 49, its box's bottom at y 63. */
class BridgeRunTest {
	private static final UUID ALEX = new UUID(0, 1);
	private static final UUID SAM = new UUID(0, 2);
	private static final Point START = at(-5, 64, 5);
	private static final Point ON_IT = at(20, 64, 5);
	private static final Point BELOW = at(20, 62.9, 5);
	private static final Point FAR_SIDE = at(55, 64, 5);

	private final BridgeRun bridge = new BridgeRun(settings(), BridgeConfig.defaults());

	/** The fields above may throw. */
	BridgeRunTest() throws DungeonException {
	}

	private static BridgeSettings settings() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		BridgeSetupTest.setParts(winter);
		return winter.room(Room.BRIDGE).bridge();
	}

	private static Point at(double x, double y, double z) {
		return BridgeSetupTest.at(x, y, z);
	}

	private BridgeRun.Step tick(Map<UUID, BridgeRun.Standing> living) {
		return bridge.tick(living, false);
	}

	private BridgeRun.Step stands(UUID player, Point at) {
		return tick(Map.of(player, new BridgeRun.Standing(at, true)));
	}

	private BridgeRun.Step inAir(UUID player, Point at) {
		return tick(Map.of(player, new BridgeRun.Standing(at, false)));
	}

	// ---- falling off ----

	@Test
	void fallingBelowTheBridgeSendsBackOnce() {
		assertEquals(List.of(), stands(ALEX, ON_IT).sentBack());
		assertEquals(List.of(), inAir(ALEX, at(20, 63.2, 5)).sentBack());
		assertFalse(bridge.isFallingOff(ALEX, ON_IT));

		assertTrue(bridge.isFallingOff(ALEX, BELOW));
		assertEquals(List.of(ALEX), inAir(ALEX, BELOW).sentBack());
		assertFalse(bridge.isFallingOff(ALEX, BELOW));
		assertEquals(List.of(), inAir(ALEX, BELOW).sentBack());
	}

	@Test
	void beingKnockedOutOfTheSideCountsToo() {
		stands(ALEX, at(20, 64, 20));
		assertEquals(List.of(), inAir(ALEX, at(20, 64.5, 22)).sentBack());
		assertEquals(List.of(), inAir(ALEX, at(20, 63.1, 24)).sentBack());

		assertEquals(List.of(ALEX), inAir(ALEX, at(20, 61, 25)).sentBack());
	}

	@Test
	void walkingOffEitherEndIsNotFalling() {
		for (Point end : List.of(START, FAR_SIDE)) {
			stands(ALEX, ON_IT);
			stands(ALEX, end);
			assertEquals(List.of(), inAir(ALEX, at(end.x(), 50, end.z())).sentBack());
		}
	}

	@Test
	void whoNeverWasOnTheBridgeIsNotSentBack() {
		assertEquals(List.of(), inAir(ALEX, BELOW).sentBack());
		assertEquals(List.of(), stands(ALEX, START).sentBack());
		assertEquals(List.of(), inAir(ALEX, BELOW).sentBack());
	}

	@Test
	void beingTeleportedAwayFromTheBridgeIsNotFalling() {
		stands(ALEX, ON_IT);
		assertEquals(List.of(), stands(ALEX, at(300, 20, 300)).sentBack());
		stands(ALEX, ON_IT);
		assertEquals(List.of(), stands(ALEX, new Point("minecraft:the_nether", 20, 20, 5, 0f, 0f)).sentBack());
	}

	@Test
	void fallingOffCountsForEachAndStillInPhaseTwoAndOnceCleared() {
		stands(ALEX, ON_IT);
		Map<UUID, BridgeRun.Standing> both = Map.of(ALEX, new BridgeRun.Standing(BELOW, false), SAM, new BridgeRun.Standing(ON_IT, true));

		assertEquals(List.of(ALEX), bridge.tick(both, true).sentBack());
		assertEquals(List.of(SAM), bridge.tick(Map.of(SAM, new BridgeRun.Standing(BELOW, false)), true).sentBack());
	}

	// ---- snowmen ----

	@Test
	void theyAppearOnceWhenSomebodyComesNear() {
		assertFalse(stands(ALEX, at(-4, 64, 5)).spawnSnowmen());
		assertTrue(stands(ALEX, at(0, 64, 5)).spawnSnowmen());
		assertFalse(stands(SAM, at(0, 64, 5)).spawnSnowmen());
	}

	@Test
	void howNearIsConfigurable() throws DungeonException {
		BridgeRun sleepy = new BridgeRun(settings(), new BridgeConfig(40, 6, 1.5, 3, 2.6, 0.7, 0.3, 1.2, 45, 1, 2.2, 0.012,
				0.02, 0.5, 120, 60, 30));

		assertFalse(sleepy.tick(Map.of(ALEX, new BridgeRun.Standing(at(30, 64, 5), true)), false).spawnSnowmen());
		assertTrue(sleepy.tick(Map.of(ALEX, new BridgeRun.Standing(at(32, 64, 5), true)), false).spawnSnowmen());
	}

	@Test
	void notForSomebodyInAnotherDimension() {
		assertFalse(stands(ALEX, new Point("minecraft:the_nether", 60, 64, 5, 0f, 0f)).spawnSnowmen());
	}

	@Test
	void theyDontAppearInAClearedRoom() {
		assertFalse(bridge.tick(Map.of(ALEX, new BridgeRun.Standing(ON_IT, true)), true).spawnSnowmen());
	}

	@Test
	void projectilesHurtThemOnceSomebodyHasReachedTheFarSide() {
		stands(ALEX, ON_IT);
		assertFalse(bridge.projectilesHurt());

		stands(ALEX, FAR_SIDE);
		assertTrue(bridge.projectilesHurt());
		stands(ALEX, ON_IT);
		assertTrue(bridge.projectilesHurt());
	}

	@Test
	void allDeadStartsPhaseTwoOnce() {
		assertFalse(stands(ALEX, START).phaseTwo());
		bridge.setSnowmenLeft(0);
		assertFalse(stands(ALEX, START).phaseTwo(), "they haven't appeared");

		stands(ALEX, ON_IT);
		bridge.setSnowmenLeft(3);
		assertFalse(stands(ALEX, ON_IT).phaseTwo());
		bridge.setSnowmenLeft(1);
		assertFalse(stands(ALEX, ON_IT).phaseTwo());
		bridge.setSnowmenLeft(0);
		assertTrue(stands(ALEX, ON_IT).phaseTwo());
		assertTrue(bridge.isPhaseTwo());
		assertFalse(stands(ALEX, ON_IT).phaseTwo());
	}

	@Test
	void whenAnAdminClearsTheRoomTheyGoAndThereIsNoPhaseTwo() {
		stands(ALEX, ON_IT);
		bridge.setSnowmenLeft(2);

		BridgeRun.Step step = bridge.tick(Map.of(), true);
		assertTrue(step.removeSnowmen());
		assertFalse(step.phaseTwo());

		bridge.setSnowmenLeft(0);
		step = bridge.tick(Map.of(), true);
		assertFalse(step.removeSnowmen());
		assertFalse(step.phaseTwo());
	}

	@Test
	void theObjectiveSaysWhatIsLeft() {
		assertEquals("Defeat the Evil Snowmen", bridge.objective());
		stands(ALEX, ON_IT);
		bridge.setSnowmenLeft(2);
		assertEquals("Defeat the Evil Snowmen (2 left)", bridge.objective());
		bridge.setSnowmenLeft(0);
		stands(ALEX, ON_IT);
		assertEquals("Solve the jigsaws", bridge.objective());
	}

	// ---- how somebody walks ----

	private void assertWalks(double x, double z) {
		assertEquals(x, bridge.walk(ALEX).x(), 1e-6);
		assertEquals(z, bridge.walk(ALEX).z(), 1e-6);
	}

	@Test
	void knowsHowSomebodyWalks() {
		assertEquals(Walk.STANDING, bridge.walk(ALEX));
		for (int i = 0; i <= 10; i++) {
			stands(ALEX, at(20 + 0.2 * i, 64, 5 - 0.1 * i));
		}
		assertWalks(0.2, -0.1);

		for (int i = 0; i <= 10; i++) {
			stands(ALEX, at(22, 64, 4));
		}
		assertWalks(0, 0);
	}

	@Test
	void aTeleportIsNoWalk() {
		for (int i = 0; i <= 10; i++) {
			stands(ALEX, at(20, 64, 5));
		}
		stands(ALEX, at(26, 64, 5));
		assertWalks(0, 0);
	}

	@Test
	void lagBurstsAreAveragedAndNobodyWalksFasterThanASprint() {
		Map<UUID, BridgeRun.Standing> spots = new HashMap<>();
		for (int i = 0; i <= 12; i++) {
			// Moves only arrive every third tick.
			spots.put(ALEX, new BridgeRun.Standing(at(20 + 0.2 * (i / 3 * 3), 64, 5), true));
			spots.put(SAM, new BridgeRun.Standing(at(20 + 0.9 * i, 64, 5), true));
			tick(spots);
		}
		assertEquals(0.2, bridge.walk(ALEX).x(), 0.06);
		assertEquals(0.3, Math.hypot(bridge.walk(SAM).x(), bridge.walk(SAM).z()), 1e-6);
	}
}
