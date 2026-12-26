package se.metacraft.winter_dungeons.core;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CompletenessTest {
	private static final String OVERWORLD = "minecraft:overworld";

	private static Dungeon complete() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setQueuePos1(new BlockLocation(OVERWORLD, 0, 64, 0));
		winter.setQueuePos2(new BlockLocation(OVERWORLD, 4, 66, 4));
		winter.setStart(new Point(OVERWORLD, 100, 64, 100, 0f, 0f));
		winter.setExit(new Point(OVERWORLD, -10, 64, -10, 0f, 0f));
		winter.setBoard(new BlockLocation(OVERWORLD, 2, 64, -2));
		winter.setBossPoint("start", new Point(OVERWORLD, 110, 64, 110, 0f, 0f));
		return winter;
	}

	@Test
	void freshDungeonIsMissingEveryPart() {
		assertEquals(List.of("Queue Zone", "Start Point", "Exit Point", "Difficulty Board", "Boss point"), new Dungeon("Winter").missingParts());
	}

	@Test
	void openIsRefusedWithTheMissingList() throws DungeonException {
		Dungeon winter = complete();
		winter.setExit(null);
		winter.setQueuePos2(null);

		DungeonException e = assertThrows(DungeonException.class, winter::open);

		assertEquals("Winter is missing: Queue Zone, Exit Point", e.getMessage());
		assertFalse(winter.isOpen());
	}

	@Test
	void openRequiresTheDifficultyBoard() throws DungeonException {
		Dungeon winter = complete();
		winter.setBoard(null);

		DungeonException e = assertThrows(DungeonException.class, winter::open);

		assertEquals("Winter is missing: Difficulty Board", e.getMessage());
	}

	@Test
	void queueZoneWithCornersInDifferentDimensionsIsMissing() throws DungeonException {
		Dungeon winter = complete();
		winter.setQueuePos2(new BlockLocation("minecraft:the_nether", 4, 66, 4));

		assertEquals(List.of("Queue Zone"), winter.missingParts());
	}

	@Test
	void completeDungeonOpensAndCloses() throws DungeonException {
		Dungeon winter = complete();

		winter.open();
		assertTrue(winter.isOpen());

		winter.close();
		assertFalse(winter.isOpen());
	}

	@Test
	void triggerUsedByASpawnPointNeedsBothCorners() throws DungeonException {
		Dungeon winter = complete();
		winter.addSpawnPoint("hall", "minecraft:zombie", 2, new Point(OVERWORLD, 0, 64, 0, 0f, 0f));
		winter.addSpawnPoint("crypt", "minecraft:zombie", 2, new Point(OVERWORLD, 0, 64, 0, 0f, 0f));
		winter.setTriggerPos1("crypt", new BlockLocation(OVERWORLD, 0, 64, 0));

		DungeonException e = assertThrows(DungeonException.class, winter::open);

		assertEquals("Winter is missing: Trigger hall, Trigger crypt", e.getMessage());
	}

	@Test
	void triggerWithBothCornersIsComplete() throws DungeonException {
		Dungeon winter = complete();
		winter.addSpawnPoint("hall", "minecraft:zombie", 2, new Point(OVERWORLD, 0, 64, 0, 0f, 0f));
		winter.addSpawnPoint("hall", "minecraft:husk", 1, new Point(OVERWORLD, 0, 64, 0, 0f, 0f));
		winter.setTriggerPos1("Hall", new BlockLocation(OVERWORLD, 0, 64, 0));
		winter.setTriggerPos2("Hall", new BlockLocation(OVERWORLD, 3, 66, 3));

		assertEquals(List.of(), winter.missingParts());
	}

	@Test
	void startTriggerAndUnusedHalfSetTriggersDontBlockOpening() throws DungeonException {
		Dungeon winter = complete();
		winter.addSpawnPoint("start", "minecraft:zombie", 2, new Point(OVERWORLD, 0, 64, 0, 0f, 0f));
		winter.setTriggerPos1("unused", new BlockLocation(OVERWORLD, 0, 64, 0));

		assertEquals(List.of(), winter.missingParts());
	}

	@Test
	void openRequiresTheBossPoint() throws DungeonException {
		Dungeon winter = complete();
		winter.setExit(null);
		winter.clearBossPoint();

		DungeonException e = assertThrows(DungeonException.class, winter::open);

		assertEquals("Winter is missing: Exit Point, Boss point", e.getMessage());
	}

	@Test
	void bossTriggerThatDoesntExistIsMissing() throws DungeonException {
		Dungeon winter = complete();
		winter.setBossPoint("throne", new Point(OVERWORLD, 0, 64, 0, 0f, 0f));

		assertEquals(List.of("Trigger throne"), winter.missingParts());
	}

	@Test
	void bossTriggerWithOneCornerIsMissing() throws DungeonException {
		Dungeon winter = complete();
		winter.setTriggerPos2("throne", new BlockLocation(OVERWORLD, 0, 64, 0));
		winter.setBossPoint("throne", new Point(OVERWORLD, 0, 64, 0, 0f, 0f));

		assertEquals(List.of("Trigger throne"), winter.missingParts());
	}

	@Test
	void bossTriggerWithCornersInDifferentDimensionsIsMissing() throws DungeonException {
		Dungeon winter = complete();
		winter.setTriggerPos1("throne", new BlockLocation(OVERWORLD, 0, 64, 0));
		winter.setTriggerPos2("throne", new BlockLocation("minecraft:the_nether", 3, 66, 3));
		winter.setBossPoint("throne", new Point(OVERWORLD, 0, 64, 0, 0f, 0f));

		assertEquals(List.of("Trigger throne"), winter.missingParts());
	}

	@Test
	void bossTriggerWithBothCornersIsComplete() throws DungeonException {
		Dungeon winter = complete();
		winter.setTriggerPos1("throne", new BlockLocation(OVERWORLD, 0, 64, 0));
		winter.setTriggerPos2("throne", new BlockLocation(OVERWORLD, 3, 66, 3));
		winter.setBossPoint("Throne", new Point(OVERWORLD, 0, 64, 0, 0f, 0f));

		assertEquals(List.of(), winter.missingParts());
	}

	@Test
	void triggerSharedByBossAndSpawnPointIsListedOnce() throws DungeonException {
		Dungeon winter = complete();
		winter.addSpawnPoint("hall", "minecraft:zombie", 2, new Point(OVERWORLD, 0, 64, 0, 0f, 0f));
		winter.setBossPoint("HALL", new Point(OVERWORLD, 0, 64, 0, 0f, 0f));

		assertEquals(List.of("Trigger hall"), winter.missingParts());
	}

	@Test
	void everyMissingPartAtOnce() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.addSpawnPoint("hall", "minecraft:zombie", 2, new Point(OVERWORLD, 0, 64, 0, 0f, 0f));

		assertEquals(List.of("Queue Zone", "Start Point", "Exit Point", "Difficulty Board", "Boss point", "Trigger hall"),
				winter.missingParts());
	}
}
