package se.metacraft.winter_dungeons.core.dungeon;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TriggerSetupTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private static final String NETHER = "minecraft:the_nether";

	private static BlockLocation block(int x, int y, int z) {
		return new BlockLocation(OVERWORLD, x, y, z);
	}

	private static Point at(double x, double y, double z) {
		return new Point(OVERWORLD, x, y, z, 0f, 0f);
	}

	@Test
	void cornersCreateAndReshapeATrigger() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");

		winter.setTriggerPos1("hall", block(0, 64, 0));
		assertNull(winter.trigger("hall").orElseThrow().box());

		winter.setTriggerPos2("hall", block(5, 66, 5));
		assertEquals(new BlockBox(OVERWORLD, 0, 64, 0, 5, 66, 5), winter.trigger("hall").orElseThrow().box());

		winter.setTriggerPos1("HALL", block(-2, 64, 0));
		assertEquals(new BlockBox(OVERWORLD, -2, 64, 0, 5, 66, 5), winter.trigger("hall").orElseThrow().box());
		assertEquals(List.of("hall"), winter.triggers().stream().map(Trigger::name).toList());
	}

	@Test
	void startTriggerHasNoBox() {
		Dungeon winter = new Dungeon("Winter");

		DungeonException e = assertThrows(DungeonException.class, () -> winter.setTriggerPos1("Start", block(0, 0, 0)));

		assertEquals("The start Trigger fires at Run start and has no box", e.getMessage());
	}

	@Test
	void triggerNamesFollowTheNameRules() {
		Dungeon winter = new Dungeon("Winter");

		assertEquals("Trigger names may only use letters, digits, _ and - (max 32)",
				assertThrows(DungeonException.class, () -> winter.setTriggerPos1("great hall", block(0, 0, 0))).getMessage());
		assertEquals("'remove' can't be a Trigger name",
				assertThrows(DungeonException.class, () -> winter.setTriggerPos1("remove", block(0, 0, 0))).getMessage());
	}

	@Test
	void spawnPointsAreNumberedInOrder() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");

		SpawnPoint first = winter.addSpawnPoint("start", "minecraft:zombie", 3, at(1.5, 64, 2.5));
		SpawnPoint second = winter.addSpawnPoint("hall", "minecraft:skeleton", 2, at(10, 64, 10));

		assertEquals(new SpawnPoint(1, "start", "minecraft:zombie", 3, at(1.5, 64, 2.5)), first);
		assertEquals(2, second.number());
		assertEquals(List.of(first, second), winter.spawnPoints());
	}

	@Test
	void spawnPointUsesTheExistingTriggersSpelling() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setTriggerPos1("Hall", block(0, 64, 0));

		assertEquals("Hall", winter.addSpawnPoint("hall", "minecraft:zombie", 1, at(0, 64, 0)).trigger());
		assertEquals("start", winter.addSpawnPoint("START", "minecraft:zombie", 1, at(0, 64, 0)).trigger());
	}

	@Test
	void spawnPointNeedsACountOfAtLeastOne() {
		Dungeon winter = new Dungeon("Winter");

		DungeonException e = assertThrows(DungeonException.class,
				() -> winter.addSpawnPoint("start", "minecraft:zombie", 0, at(0, 64, 0)));

		assertEquals("Count must be at least 1", e.getMessage());
	}

	@Test
	void spawnPointNeedsAMobType() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		java.util.function.Predicate<String> mobTypes = "minecraft:zombie"::equals;

		DungeonException e = assertThrows(DungeonException.class,
				() -> winter.addSpawnPoint("start", "minecraft:boat", 1, at(0, 64, 0), mobTypes));

		assertEquals("minecraft:boat is not a mob type", e.getMessage());
		assertTrue(winter.spawnPoints().isEmpty());
		assertEquals(1, winter.addSpawnPoint("start", "minecraft:zombie", 1, at(0, 64, 0), mobTypes).number());
	}

	@Test
	void removingASpawnPointKeepsTheOtherNumbers() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.addSpawnPoint("start", "minecraft:zombie", 1, at(0, 64, 0));
		winter.addSpawnPoint("start", "minecraft:husk", 1, at(5, 64, 0));
		winter.addSpawnPoint("start", "minecraft:stray", 1, at(9, 64, 0));

		assertEquals("minecraft:husk", winter.removeSpawnPoint(2).type());

		assertEquals(List.of(1, 3), winter.spawnPoints().stream().map(SpawnPoint::number).toList());
		assertEquals(4, winter.addSpawnPoint("start", "minecraft:zombie", 1, at(0, 64, 0)).number());
		assertEquals("Winter has no spawn point #2",
				assertThrows(DungeonException.class, () -> winter.removeSpawnPoint(2)).getMessage());
	}

	@Test
	void nearestSpawnPointIsInTheSameDimension() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.addSpawnPoint("start", "minecraft:zombie", 1, at(0, 64, 0));
		winter.addSpawnPoint("start", "minecraft:husk", 1, at(10, 64, 0));
		winter.addSpawnPoint("start", "minecraft:blaze", 1, new Point(NETHER, 7, 64, 0, 0f, 0f));

		assertEquals(2, winter.nearestSpawnPoint(at(7, 64, 0)).number());
		assertEquals("Winter has no spawn points in this dimension", assertThrows(DungeonException.class,
				() -> winter.nearestSpawnPoint(new Point("minecraft:the_end", 0, 64, 0, 0f, 0f))).getMessage());
	}

	@Test
	void triggerInUseCantBeRemoved() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setTriggerPos1("hall", block(0, 64, 0));
		winter.addSpawnPoint("hall", "minecraft:zombie", 1, at(0, 64, 0));
		winter.addSpawnPoint("start", "minecraft:zombie", 1, at(0, 64, 0));
		winter.addSpawnPoint("Hall", "minecraft:zombie", 1, at(0, 64, 0));

		DungeonException e = assertThrows(DungeonException.class, () -> winter.removeTrigger("hall"));

		assertEquals("Trigger hall is used by spawn point #1, #3", e.getMessage());
		assertTrue(winter.trigger("hall").isPresent());
	}

	@Test
	void unusedTriggerIsRemoved() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setTriggerPos1("hall", block(0, 64, 0));

		assertEquals("hall", winter.removeTrigger("HALL").name());

		assertEquals(List.of(), winter.triggers());
		assertEquals("Winter has no Trigger named hall",
				assertThrows(DungeonException.class, () -> winter.removeTrigger("hall")).getMessage());
	}

	@Test
	void bossPointIsSetAndReplaced() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setTriggerPos1("Throne", block(0, 64, 0));

		assertEquals(new BossPoint("Throne", at(1, 64, 1)), winter.setBossPoint("throne", at(1, 64, 1)));
		winter.setBossPoint("START", at(2, 64, 2));

		assertEquals(new BossPoint("start", at(2, 64, 2)), winter.bossPoint());
	}

	@Test
	void bossTriggerFollowsTheNameRules() {
		Dungeon winter = new Dungeon("Winter");

		assertEquals("'remove' can't be a Trigger name",
				assertThrows(DungeonException.class, () -> winter.setBossPoint("remove", at(0, 64, 0))).getMessage());
		assertNull(winter.bossPoint());
	}

	@Test
	void triggerUsedByTheBossCantBeRemoved() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setTriggerPos1("throne", block(0, 64, 0));
		winter.setBossPoint("Throne", at(0, 64, 0));

		DungeonException e = assertThrows(DungeonException.class, () -> winter.removeTrigger("throne"));

		assertEquals("Trigger throne is used by the Boss", e.getMessage());
		assertTrue(winter.trigger("throne").isPresent());
	}

	@Test
	void triggerUsedBySpawnPointsAndTheBossNamesBoth() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setTriggerPos1("hall", block(0, 64, 0));
		winter.addSpawnPoint("hall", "minecraft:zombie", 1, at(0, 64, 0));
		winter.setBossPoint("hall", at(0, 64, 0));

		DungeonException e = assertThrows(DungeonException.class, () -> winter.removeTrigger("hall"));

		assertEquals("Trigger hall is used by spawn point #1 and the Boss", e.getMessage());
	}

	@Test
	void triggerIsFreeAgainOnceTheBossMoves() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setTriggerPos1("hall", block(0, 64, 0));
		winter.setBossPoint("hall", at(0, 64, 0));
		winter.setBossPoint("start", at(0, 64, 0));

		assertEquals("hall", winter.removeTrigger("hall").name());
	}
}
