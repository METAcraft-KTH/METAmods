package se.metacraft.winter_dungeons.core.presents;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.room.Room;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PresentsRunTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private static final UUID ALEX = new UUID(0, 1);
	private static final UUID SAM = new UUID(0, 2);

	private static Point at(double x, double y, double z) {
		return new Point(OVERWORLD, x, y, z, 0f, 0f);
	}

	/** Four in the Bridge, at x = 0.5, 10.5, 20.5 and 30.5, and four in the Maze, 100 further on. */
	private static PresentsRun run() {
		PresentsRun run = new PresentsRun(4, List.of(Room.BRIDGE, Room.MAZE));
		run.place(Room.BRIDGE, List.of(at(0.5, 64, 0.5), at(10.5, 64, 0.5), at(20.5, 64, 0.5), at(30.5, 64, 0.5)));
		run.place(Room.MAZE, List.of(at(100.5, 64, 0.5), at(110.5, 64, 0.5), at(120.5, 64, 0.5), at(130.5, 64, 0.5)));
		return run;
	}

	private static int collectedAt(Point position) {
		return run().tick(Map.of(ALEX, position)).size();
	}

	@Test
	void aPresentIsCollectedByTouchingItOnce() {
		PresentsRun run = run();

		assertEquals(List.of(), run.tick(Map.of(ALEX, at(5, 64, 0.5))));
		List<PresentsRun.Collected> collected = run.tick(Map.of(ALEX, at(10.2, 64, 0.5)));

		assertEquals(1, collected.size());
		assertEquals(ALEX, collected.getFirst().player());
		assertEquals(at(10.5, 64, 0.5), collected.getFirst().present().at());
		assertEquals(1, run.carried());
		assertEquals(7, run.lying().size());
		assertEquals(List.of(), run.tick(Map.of(ALEX, at(10.2, 64, 0.5))));
	}

	@Test
	void touchingMeansTheBodyReachesIt() {
		assertEquals(1, collectedAt(at(10.5, 64, 0.5)));
		assertEquals(1, collectedAt(at(11.1, 64.5, 0.9)), "beside it, half a block higher");
		assertEquals(1, collectedAt(at(10.5, 63, 0.5)), "at face height");
		assertEquals(0, collectedAt(at(11.5, 64, 0.5)), "one block away");
		assertEquals(0, collectedAt(at(10.5, 62, 0.5)), "over their head, where a floor could be between");
		assertEquals(0, collectedAt(at(10.5, 65, 0.5)), "jumped over it, or a floor between");
		assertEquals(0, collectedAt(new Point("minecraft:the_nether", 10.5, 64, 0.5, 0f, 0f)));
	}

	@Test
	void onlyOneOfTwoTouchingItAtOnceCollectsIt() {
		assertEquals(1, run().tick(Map.of(ALEX, at(0.5, 64, 0.5), SAM, at(0.6, 64, 0.5))).size());
	}

	@Test
	void theCounterIsSharedByTheParty() {
		PresentsRun run = run();
		assertEquals("Presents 0", run.counter());

		run.tick(Map.of(ALEX, at(0.5, 64, 0.5), SAM, at(130.5, 64, 0.5)));
		assertEquals("Presents 2", run.counter());

		assertEquals(2, run.turnIn());
		assertEquals("Presents 2", run.counter());
		run.tick(Map.of(SAM, at(120.5, 64, 0.5)));
		assertEquals("Presents 3", run.counter());
	}

	@Test
	void turningInTakesAllThatAreCarried() {
		PresentsRun run = run();
		assertEquals(0, run.turnIn());
		run.tick(Map.of(ALEX, at(0.5, 64, 0.5)));
		run.tick(Map.of(SAM, at(10.5, 64, 0.5)));

		assertEquals(2, run.turnIn());

		assertEquals(0, run.carried());
		assertEquals(2, run.turnedIn());
		assertEquals(0, run.turnIn());
		assertEquals(2, run.turnedIn());
	}

	@Test
	void roomsCanBeFilledLater() {
		PresentsRun run = new PresentsRun(4, List.of(Room.RAILS, Room.MAZE));
		assertEquals(Set.of(Room.RAILS, Room.MAZE), run.waiting());
		assertEquals(8, run.offered());

		run.place(Room.RAILS, List.of(at(0, 64, 0), at(1, 64, 0), at(2, 64, 0), at(3, 64, 0)));
		assertEquals(Set.of(Room.MAZE), run.waiting());
		assertEquals(8, run.offered());

		run.place(Room.MAZE, List.of(at(50, 64, 0)));
		assertEquals(Set.of(), run.waiting());
		assertEquals(5, run.offered(), "a Room without enough places");
	}

	@Test
	void markedSpotsAreChosenAtRandomEachOnce() {
		List<Point> marked = List.of(at(0, 64, 0), at(1, 64, 0), at(2, 64, 0), at(3, 64, 0), at(4, 64, 0), at(5, 64, 0));
		Set<Point> used = new HashSet<>();
		for (int seed = 0; seed < 50; seed++) {
			List<Point> chosen = PresentsRun.choose(marked, 4, new Random(seed));
			assertEquals(4, new HashSet<>(chosen).size());
			used.addAll(chosen);
		}
		assertEquals(new HashSet<>(marked), used);
		assertEquals(6, PresentsRun.choose(marked, 8, new Random(0)).size());
	}
}
