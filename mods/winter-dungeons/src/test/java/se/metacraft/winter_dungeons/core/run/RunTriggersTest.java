package se.metacraft.winter_dungeons.core.run;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.SpawnPoint;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class RunTriggersTest {
	private static final String OVERWORLD = "minecraft:overworld";

	private static Point at(double x, double y, double z) {
		return new Point(OVERWORLD, x, y, z, 0f, 0f);
	}

	private static Dungeon winter() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setTriggerPos1("hall", new BlockLocation(OVERWORLD, 0, 64, 0));
		winter.setTriggerPos2("hall", new BlockLocation(OVERWORLD, 4, 66, 4));
		winter.setTriggerPos1("crypt", new BlockLocation(OVERWORLD, 20, 64, 20));
		winter.setTriggerPos2("crypt", new BlockLocation(OVERWORLD, 24, 66, 24));
		winter.addSpawnPoint("start", "minecraft:zombie", 3, at(1, 64, 1));
		winter.addSpawnPoint("hall", "minecraft:skeleton", 2, at(2, 64, 2));
		winter.addSpawnPoint("crypt", "minecraft:husk", 1, at(22, 64, 22));
		winter.addSpawnPoint("hall", "minecraft:spider", 1, at(3, 64, 3));
		return winter;
	}

	@Test
	void startFiresOnceWithItsSpawnPoints() throws DungeonException {
		RunTriggers triggers = RunTriggers.of(winter());

		List<FiredTrigger> fired = triggers.start();

		assertEquals(1, fired.size());
		assertEquals("start", fired.getFirst().name());
		assertEquals(List.of("minecraft:zombie"), fired.getFirst().spawnPoints().stream().map(SpawnPoint::type).toList());
		assertEquals(List.of(), triggers.start());
	}

	@Test
	void startFiresEvenWithoutSpawnPoints() {
		assertEquals("start", RunTriggers.of(new Dungeon("Winter")).start().getFirst().name());
	}

	@Test
	void boxTriggerFiresWhenSomeoneIsInside() throws DungeonException {
		RunTriggers triggers = RunTriggers.of(winter());

		assertEquals(List.of(), triggers.enter(List.of(at(10, 64, 10))));
		List<FiredTrigger> fired = triggers.enter(List.of(at(10, 64, 10), at(4.9, 66.5, 0.1)));

		assertEquals(1, fired.size());
		assertEquals("hall", fired.getFirst().name());
		assertEquals(List.of(2, 4), fired.getFirst().spawnPoints().stream().map(SpawnPoint::number).toList());
	}

	@Test
	void aFiredBoxTriggerIsHeardWithin32BlocksOfItsBox() throws DungeonException {
		FiredTrigger hall = RunTriggers.of(winter()).enter(List.of(at(4.9, 66.5, 0.1))).getFirst();

		assertTrue(hall.heardAt(at(2, 65, 0)));
		assertTrue(hall.heardAt(at(4.9 + 31, 65, 0)));
		assertFalse(hall.heardAt(at(5 + 33, 65, 0)));
		assertFalse(hall.heardAt(new Point("minecraft:the_nether", 2, 65, 0, 0f, 0f)));
	}

	@Test
	void theStartTriggerHasNoBoxSoItIsNotHeard() throws DungeonException {
		FiredTrigger start = RunTriggers.of(winter()).start().getFirst();

		assertFalse(start.heardAt(at(0, 64, 0)));
	}

	@Test
	void boxTriggerFiresOnlyOncePerRun() throws DungeonException {
		RunTriggers triggers = RunTriggers.of(winter());
		triggers.enter(List.of(at(1, 64, 1)));

		assertEquals(List.of(), triggers.enter(List.of(at(1, 64, 1))));
		assertEquals(List.of(), triggers.enter(List.of(at(2, 65, 2), at(3, 64, 3))));
	}

	@Test
	void eachRunHasItsOwnFiredTriggers() throws DungeonException {
		Dungeon winter = winter();
		RunTriggers first = RunTriggers.of(winter);
		first.enter(List.of(at(1, 64, 1)));

		assertEquals(1, RunTriggers.of(winter).enter(List.of(at(1, 64, 1))).size());
	}

	@Test
	void severalTriggersCanFireInOneTick() throws DungeonException {
		RunTriggers triggers = RunTriggers.of(winter());

		List<FiredTrigger> fired = triggers.enter(List.of(at(22, 64, 22), at(1, 64, 1)));

		assertEquals(List.of("crypt", "hall"), fired.stream().map(FiredTrigger::name).toList());
	}

	@Test
	void otherDimensionDoesNotCount() throws DungeonException {
		RunTriggers triggers = RunTriggers.of(winter());

		assertEquals(List.of(), triggers.enter(List.of(new Point("minecraft:the_nether", 1, 64, 1, 0f, 0f))));
	}

	@Test
	void halfSetTriggerNeverFires() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setTriggerPos1("hall", new BlockLocation(OVERWORLD, 1, 64, 1));

		assertEquals(List.of(), RunTriggers.of(winter).enter(List.of(at(1, 64, 1))));
	}

	@Test
	void setupChangesDuringARunDontAffectIt() throws DungeonException {
		Dungeon winter = winter();
		RunTriggers triggers = RunTriggers.of(winter);
		winter.removeSpawnPoint(2);
		winter.setTriggerPos2("hall", new BlockLocation(OVERWORLD, 0, 64, 0));

		List<FiredTrigger> fired = triggers.enter(List.of(at(3, 64, 3)));

		assertEquals(List.of(2, 4), fired.getFirst().spawnPoints().stream().map(SpawnPoint::number).toList());
	}

	@Test
	void bossSpawnsWithItsBoxTriggerOnly() throws DungeonException {
		Dungeon winter = winter();
		winter.setBossPoint("Crypt", at(23, 64, 23));
		RunTriggers triggers = RunTriggers.of(winter);

		assertEquals(Optional.empty(), triggers.start().getFirst().boss());
		List<FiredTrigger> fired = triggers.enter(List.of(at(22, 64, 22), at(1, 64, 1)));

		assertEquals(Optional.of(at(23, 64, 23)), fired.get(0).boss());
		assertEquals(Optional.empty(), fired.get(1).boss());
	}

	@Test
	void bossOnTheStartTriggerSpawnsAtRunStart() throws DungeonException {
		Dungeon winter = winter();
		winter.setBossPoint("start", at(5, 64, 5));

		assertEquals(Optional.of(at(5, 64, 5)), RunTriggers.of(winter).start().getFirst().boss());
	}

	@Test
	void bossTriggerWithoutSpawnPointsStillFires() throws DungeonException {
		Dungeon winter = winter();
		winter.setTriggerPos1("throne", new BlockLocation(OVERWORLD, 40, 64, 40));
		winter.setTriggerPos2("throne", new BlockLocation(OVERWORLD, 44, 66, 44));
		winter.setBossPoint("throne", at(42, 64, 42));
		RunTriggers triggers = RunTriggers.of(winter);

		List<FiredTrigger> fired = triggers.enter(List.of(at(41, 65, 41)));

		assertEquals(List.of(), fired.getFirst().spawnPoints());
		assertEquals(Optional.of(at(42, 64, 42)), fired.getFirst().boss());
	}

	@Test
	void movingTheBossDuringARunDoesntAffectIt() throws DungeonException {
		Dungeon winter = winter();
		winter.setBossPoint("hall", at(1, 64, 1));
		RunTriggers triggers = RunTriggers.of(winter);
		winter.setBossPoint("start", at(9, 64, 9));

		assertEquals(Optional.of(at(1, 64, 1)), triggers.enter(List.of(at(1, 64, 1))).getFirst().boss());
	}
}
