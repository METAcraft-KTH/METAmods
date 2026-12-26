package se.metacraft.winter_dungeons.core.rails;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.geometry.Side;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static se.metacraft.winter_dungeons.core.rails.RailShape.*;
import static org.junit.jupiter.api.Assertions.*;

class RailsRunTest {
	/** Half a block per tick: a block takes two ticks. */
	private static final double SPEED = 0.5;
	private static final int RETURN_TICKS = 10;

	private final Map<Cell, RailShape> rails = new HashMap<>();
	private RailsRun run;

	private static Cell cell(int x, int z) {
		return new Cell(x, 0, z);
	}

	private void rail(int x, int z, RailShape shape) {
		rails.put(cell(x, z), shape);
	}

	/** East-west rails on z = 0. */
	private void line(int fromX, int toX) {
		for (int x = fromX; x <= toX; x++) {
			rail(x, 0, EAST_WEST);
		}
	}

	private void start(Cell start, Side facing, List<Cell> stations, Cell gateEnd, Integer... fuel) {
		run = new RailsRun(start, facing, stations, gateEnd, List.of(fuel), SPEED, RETURN_TICKS);
	}

	/** From (0, 0) eastwards to a gate far away. */
	private void startEast(int fuel) {
		start(cell(0, 0), Side.EAST, List.of(), cell(1000, 0), fuel);
	}

	private RailsRun.Step tick() {
		return run.tick(at -> Optional.ofNullable(rails.get(at)));
	}

	private void ticks(int count) {
		for (int i = 0; i < count; i++) {
			tick();
		}
	}

	private void turn() {
		run.turn(at -> Optional.ofNullable(rails.get(at)));
	}

	@Test
	void theCartDrivesAlongTheRailsAtItsSpeed() {
		line(0, 10);
		startEast(10);
		assertEquals(0.5, run.x());

		ticks(3);

		assertEquals(2.0, run.x(), 1e-9);
		assertEquals(0.5, run.z(), 1e-9);
		ticks(1);
		assertEquals(2.5, run.x(), 1e-9);
	}

	@Test
	void everyBlockTakesOneFuel() {
		line(0, 10);
		startEast(10);

		ticks(6);

		assertEquals(7, run.fuel());
		assertEquals(10, run.fullFuel());
	}

	@Test
	void atTheEndOfTheRailsItWaitsAndUsesNothing() {
		line(0, 2);
		startEast(10);

		ticks(100);

		assertEquals(2.5, run.x(), 1e-9);
		assertEquals(8, run.fuel());
		assertEquals(RailsRun.State.WAITING, run.state());

		line(3, 4);
		ticks(1);
		assertEquals(RailsRun.State.DRIVING, run.state());
		ticks(10);
		assertEquals(4.5, run.x(), 1e-9);
	}

	@Test
	void itFollowsBends() {
		line(0, 1);
		rail(2, 0, SOUTH_WEST);
		rail(2, 1, NORTH_SOUTH);
		rail(2, 2, NORTH_EAST);
		rail(3, 2, EAST_WEST);
		startEast(10);

		ticks(50);

		assertEquals(3.5, run.x(), 1e-9);
		assertEquals(2.5, run.z(), 1e-9);
		assertEquals(5, run.fuel());
	}

	@Test
	void itClimbsAndDescends() {
		rail(0, 0, EAST_WEST);
		rails.put(new Cell(1, 0, 0), ASCENDING_EAST);
		rails.put(new Cell(2, 1, 0), EAST_WEST);
		rails.put(new Cell(3, 0, 0), ASCENDING_WEST);
		rail(4, 0, EAST_WEST);
		startEast(10);

		ticks(2);
		assertEquals(0.5, run.y(), 1e-9);
		ticks(2);
		assertEquals(1, run.y(), 1e-9);
		assertEquals(2.5, run.x(), 1e-9);
		ticks(50);

		assertEquals(0, run.y(), 1e-9);
		assertEquals(4.5, run.x(), 1e-9);
	}

	@Test
	void railsThatDontMeetArentConnected() {
		line(0, 1);
		rail(2, 0, NORTH_SOUTH);
		startEast(10);
		ticks(50);
		assertEquals(1.5, run.x(), 1e-9);

		// One higher, but nothing leads up to it.
		rails.remove(cell(2, 0));
		rails.put(new Cell(2, 1, 0), EAST_WEST);
		ticks(50);
		assertEquals(1.5, run.x(), 1e-9);
	}

	@Test
	void theFirstRailLaidAtTheStartDecidesTheWay() {
		rail(0, 0, EAST_WEST);
		rail(-1, 0, EAST_WEST);
		startEast(10);

		ticks(10);

		assertEquals(-0.5, run.x(), 1e-9);
	}

	@Test
	void ifSeveralWaysLeadFromTheStartItGoesWhereItFaces() {
		line(-3, 3);
		startEast(10);
		ticks(2);
		assertEquals(1.5, run.x(), 1e-9);
	}

	@Test
	void aStationRefillsWithoutStopping() {
		line(0, 10);
		start(cell(0, 0), Side.EAST, List.of(cell(3, 0)), cell(10, 0), 5, 9);

		ticks(5);
		assertEquals(2, run.fuel());
		RailsRun.Step step = tick();

		assertEquals(Optional.of(1), step.station());
		assertEquals(9, run.fuel());
		assertEquals(9, run.fullFuel());
		assertEquals(3.5, run.x(), 1e-9);
		ticks(2);
		assertEquals(4.5, run.x(), 1e-9);
	}

	@Test
	void theLastFuelReachesTheStation() {
		line(0, 10);
		start(cell(0, 0), Side.EAST, List.of(cell(3, 0)), cell(10, 0), 3, 9);

		ticks(6);

		assertEquals(9, run.fuel());
	}

	@Test
	void theGateEndIsReachedOnce() {
		line(0, 10);
		start(cell(0, 0), Side.EAST, List.of(), cell(2, 0), 5);

		ticks(3);
		assertFalse(run.state() == RailsRun.State.ARRIVED);
		assertTrue(tick().reachedGate());
		assertEquals(RailsRun.State.ARRIVED, run.state());

		assertFalse(tick().reachedGate());
		assertEquals(2.5, run.x(), 1e-9);
	}

	@Test
	void withoutFuelItReturnsToItsLastStationAfterAWhile() {
		line(0, 20);
		start(cell(0, 0), Side.EAST, List.of(cell(3, 0)), cell(20, 0), 5, 4);
		ticks(6 + 8);
		assertEquals(7.5, run.x(), 1e-9);
		assertEquals(0, run.fuel());

		assertEquals(RailsRun.State.DRIVING, run.state());
		for (int i = 1; i < RETURN_TICKS; i++) {
			assertFalse(tick().returned());
			assertEquals(RailsRun.State.EMPTY, run.state());
			assertEquals(7.5, run.x(), 1e-9);
		}
		assertTrue(tick().returned());

		assertEquals(3.5, run.x(), 1e-9);
		assertEquals(4, run.fuel());
		// It goes on the way it did before.
		ticks(2);
		assertEquals(4.5, run.x(), 1e-9);
	}

	@Test
	void beforeTheFirstStationItReturnsToTheStart() {
		line(0, 20);
		startEast(2);

		ticks(4 + RETURN_TICKS);

		assertEquals(0.5, run.x(), 1e-9);
		assertEquals(2, run.fuel());
	}

	@Test
	void aLoopThroughItsStationGoesOnUntilSomebodyOpensIt() {
		rail(0, 0, EAST_WEST);
		rail(1, 0, SOUTH_WEST);
		rail(1, 1, NORTH_WEST);
		rail(0, 1, EAST_WEST);
		rail(-1, 1, NORTH_EAST);
		rail(-1, 0, SOUTH_EAST);
		startEast(13);

		ticks(2 * 6);
		assertEquals(13, run.fuel());
		assertEquals(0.5, run.x(), 1e-9);
		ticks(1000);
		assertEquals(RailsRun.State.DRIVING, run.state());

		rails.remove(cell(1, 1));
		ticks(100);
		assertEquals(RailsRun.State.WAITING, run.state());
		assertEquals(1.25, run.x(), 1e-9);
		assertEquals(0.75, run.z(), 1e-9);
	}

	@Test
	void aLoopAwayFromEveryStationRunsDryAndTheCartReturns() {
		line(0, 3);
		rail(4, 0, EAST_WEST);
		rail(5, 0, SOUTH_WEST);
		rail(5, 1, NORTH_WEST);
		rail(4, 1, EAST_WEST);
		rail(3, 1, NORTH_EAST);
		startEast(30);
		ticks(2 * 4);
		rail(3, 0, SOUTH_EAST); // the switch: now it is a loop, the way back is cut off

		ticks(2 * 26);
		assertEquals(0, run.fuel());
		ticks(RETURN_TICKS);

		assertEquals(0.5, run.x(), 1e-9);
		assertEquals(30, run.fuel());
	}

	@Test
	void turnedAroundAtADeadEndItDrivesBack() {
		line(0, 1);
		rail(2, 0, SOUTH_WEST);
		startEast(10);
		ticks(50);
		assertEquals(RailsRun.State.WAITING, run.state());

		turn();
		ticks(50);

		assertEquals(0.5, run.x(), 1e-9);
		assertEquals(RailsRun.State.WAITING, run.state());
	}

	@Test
	void turnedAroundWhileDrivingItGoesBackToTheBlockItLeft() {
		line(0, 10);
		startEast(10);
		ticks(5);
		assertEquals(3.0, run.x(), 1e-9);

		turn();

		assertEquals(3.0, run.x(), 1e-9);
		ticks(1);
		assertEquals(2.5, run.x(), 1e-9);
		ticks(1);
		assertEquals(2.0, run.x(), 1e-9);
	}

	@Test
	void turningBackAndForthGainsNothing() {
		line(0, 10);
		startEast(10);
		ticks(4);
		assertEquals(8, run.fuel());
		for (int i = 0; i < 4; i++) {
			tick();
			turn();
			tick();
		}
		assertTrue(run.fuel() <= 7, "fuel " + run.fuel());
		assertTrue(run.fuel() >= 0);
	}

	@Test
	void withTheTrackTakenAwayBehindItACartCanStillBeTurnedOntoNewRails() {
		line(0, 5);
		startEast(10);
		ticks(50);
		for (int x = 0; x < 5; x++) {
			rails.remove(cell(x, 0));
		}
		turn();
		ticks(50);
		assertEquals(5.5, run.x(), 1e-9);
		assertEquals(RailsRun.State.WAITING, run.state());

		rail(4, 0, EAST_WEST);
		ticks(50);
		assertEquals(4.5, run.x(), 1e-9);
	}

	@Test
	void theRailUnderItMayBendAnotherWayWhileItWaits() {
		line(0, 2);
		startEast(10);
		ticks(50);

		// Taken up behind it, and laid on to the south: neither the way back nor straight on is left.
		rails.remove(cell(1, 0));
		rail(2, 0, NORTH_SOUTH);
		rail(2, 1, NORTH_SOUTH);
		ticks(50);

		assertEquals(1.5, run.z(), 1e-9);
	}

	@Test
	void aUTurnBringsItBackToItsStationWhichRefillsIt() {
		// Along z = 0 to a U-turn into z = 1, which leads back west past the start.
		line(0, 3);
		rail(4, 0, SOUTH_WEST);
		rail(4, 1, NORTH_WEST);
		for (int x = 1; x <= 3; x++) {
			rail(x, 1, EAST_WEST);
		}
		rail(0, 1, NORTH_EAST);
		rail(0, 0, SOUTH_EAST);
		startEast(12);

		ticks(2 * 10);

		assertEquals(12, run.fuel());
		assertEquals(RailsRun.State.DRIVING, run.state());
	}

	@Test
	void ifTheRailUnderItVanishesItReturnsToItsStation() {
		line(0, 5);
		startEast(10);
		ticks(50);
		rails.remove(cell(5, 0));

		ticks(1);
		assertEquals(RailsRun.State.DERAILED, run.state());
		ticks(RETURN_TICKS - 1);

		assertEquals(0.5, run.x(), 1e-9);
		assertEquals(10, run.fuel());
	}

	@Test
	void withoutARailAtItsStationItWaitsThere() {
		startEast(10);

		ticks(5 * RETURN_TICKS);

		assertEquals(0.5, run.x(), 1e-9);
		line(0, 2);
		ticks(50);
		assertEquals(2.5, run.x(), 1e-9);
	}

	@Test
	void theRailUnderItIsTheOneItStandsOnOrBothItIsBetween() {
		line(0, 5);
		startEast(10);
		assertTrue(run.isOn(cell(0, 0)));
		assertFalse(run.isOn(cell(1, 0)));

		ticks(1);
		assertTrue(run.isOn(cell(0, 0)));
		assertTrue(run.isOn(cell(1, 0)));
		assertFalse(run.isOn(cell(2, 0)));
	}

	@Test
	void anEarlierStationRefillsForItsOwnLeg() {
		line(0, 10);
		start(cell(0, 0), Side.EAST, List.of(cell(2, 0)), cell(10, 0), 5, 20);
		ticks(8);
		assertEquals(18, run.fuel());
		turn();
		ticks(2 * 4);

		assertEquals(5, run.fullFuel());
		assertEquals(0.5, run.x(), 1e-9);
	}

	@Test
	void aTurnOnTheWayOutOfFuelDoesNotHelp() {
		line(0, 20);
		startEast(2);
		ticks(4 + 3);
		turn();
		ticks(1);
		assertEquals(2.5, run.x(), 1e-9);
		ticks(RETURN_TICKS - 4);
		assertEquals(0.5, run.x(), 1e-9);
	}

	@Test
	void sentBackItStandsAtTheStartWithItsFuelAgain() {
		line(0, 20);
		start(cell(0, 0), Side.EAST, List.of(cell(5, 0)), cell(1000, 0), 6, 3);
		ticks(20); // past the station, which loads 3
		assertEquals(1, run.lastStation());
		assertFalse(run.isAtStation());

		run.resetToStart(at -> Optional.ofNullable(rails.get(at)));

		assertEquals(0, run.lastStation());
		assertEquals(6, run.fuel());
		assertTrue(run.isAtStation());
		assertEquals(RailsRun.State.WAITING, run.state());
		assertEquals(0.5, run.x(), 1e-9);
		assertEquals(Side.EAST, run.heading());
		ticks(4);
		assertEquals(RailsRun.State.DRIVING, run.state(), "and leaves the way it faced at the start");
	}
}
