package se.metacraft.winter_dungeons.core.setup;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.*;

class DungeonInfoTest {
	private static final String OVERWORLD = "minecraft:overworld";

	@Test
	void freshDungeonShowsDefaultsAndUnsetPoints() {
		Dungeon winter = new Dungeon("Winter");

		assertEquals(List.of(
				new InfoLine("Status", "closed"),
				new InfoLine("Missing", "Queue Zone, Start Point, Exit Point, Difficulty Board, Boss point"),
				new InfoLine("Base time", "60 min"),
				new InfoLine("Max players", "none"),
				new InfoLine("Display name", "Winter (not set)"),
				new InfoLine("Colour scheme", "default"),
				new InfoLine("Queue Zone", "not set"),
				new InfoLine("Start Point", "not set"),
				new InfoLine("Exit Point", "not set"),
				new InfoLine("Difficulty Board", "not set"),
				new InfoLine("Boss point", "not set"),
				new InfoLine("Triggers", "none")
		), DungeonInfo.describe(winter));
	}

	@Test
	void setUpDungeonShowsAllPointsWithBlockCoordinates() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setBaseTimeMinutes(20);
		winter.setMaxPlayers(OptionalInt.of(6));
		winter.setQueuePos1(new BlockLocation(OVERWORLD, 10, 64, 10));
		winter.setQueuePos2(new BlockLocation(OVERWORLD, 14, 66, 12));
		winter.setStart(new Point(OVERWORLD, 120.7, 64.0, -39.2, 90f, 0f));
		winter.setExit(new Point("minecraft:the_nether", -3.5, 70.0, 8.5, 0f, 10f));
		winter.setBoard(new BlockLocation(OVERWORLD, 12, 64, 9));
		winter.setBossPoint("start", new Point(OVERWORLD, 130.5, 65.0, -50.5, 0f, 0f));

		assertEquals(List.of(
				new InfoLine("Status", "closed"),
				new InfoLine("Missing", "none"),
				new InfoLine("Base time", "20 min"),
				new InfoLine("Max players", "6"),
				new InfoLine("Display name", "Winter (not set)"),
				new InfoLine("Colour scheme", "default"),
				new InfoLine("Queue Zone", "10 64 10 to 14 66 12"),
				new InfoLine("Start Point", "120 64 -40"),
				new InfoLine("Exit Point", "-4 70 8 in minecraft:the_nether"),
				new InfoLine("Difficulty Board", "12 64 9"),
				new InfoLine("Boss point", "130 65 -51 (Trigger start)"),
				new InfoLine("Trigger start", "fires at Run start")
		), DungeonInfo.describe(winter));
	}

	@Test
	void halfSetQueueZoneShowsWhichCornerIsMissing() {
		Dungeon winter = new Dungeon("Winter");
		winter.setQueuePos2(new BlockLocation(OVERWORLD, 1, 2, 3));

		assertTrue(DungeonInfo.describe(winter).contains(
				new InfoLine("Queue Zone", "pos1 not set, pos2 1 2 3")));
	}

	@Test
	void runningDungeonShowsTimeLeft() {
		Dungeon winter = new Dungeon("Winter");

		assertEquals(new InfoLine("Status", "closed, running (4:12 left)"),
				DungeonInfo.describe(winter, OptionalLong.of((4 * 60 + 12) * 20)).get(0));
	}

	@Test
	void triggersAreListedWithTheirNumberedSpawnPoints() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setTriggerPos1("hall", new BlockLocation(OVERWORLD, 0, 64, 0));
		winter.setTriggerPos2("hall", new BlockLocation(OVERWORLD, 4, 66, 4));
		winter.setTriggerPos1("attic", new BlockLocation(OVERWORLD, 9, 80, 9));
		winter.addSpawnPoint("hall", "minecraft:skeleton", 2, new Point(OVERWORLD, 2.5, 64, 2.5, 0f, 0f));
		winter.addSpawnPoint("start", "minecraft:zombie", 3, new Point(OVERWORLD, 1, 64, -1.5, 0f, 0f));
		winter.addSpawnPoint("crypt", "minecraft:husk", 1, new Point("minecraft:the_nether", 7, 30, 7, 0f, 0f));
		winter.addSpawnPoint("hall", "othermod:ghoul", 4, new Point(OVERWORLD, 3, 64, 3, 0f, 0f));

		List<InfoLine> lines = DungeonInfo.describe(winter);

		assertEquals(List.of(
				new InfoLine("Trigger start", "fires at Run start"),
				new InfoLine("  #2", "zombie × 3 at 1 64 -2"),
				new InfoLine("Trigger attic", "pos1 9 80 9, pos2 not set"),
				new InfoLine("Trigger hall", "0 64 0 to 4 66 4"),
				new InfoLine("  #1", "skeleton × 2 at 2 64 2"),
				new InfoLine("  #4", "othermod:ghoul × 4 at 3 64 3"),
				new InfoLine("Trigger crypt", "not set"),
				new InfoLine("  #3", "husk × 1 at 7 30 7 in minecraft:the_nether")
		), lines.subList(lines.indexOf(new InfoLine("Boss point", "not set")) + 1, lines.size()));
	}

	@Test
	void bossTriggerThatDoesntExistYetIsListed() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setBossPoint("throne", new Point(OVERWORLD, 5, 70, 5, 0f, 0f));

		List<InfoLine> lines = DungeonInfo.describe(winter);

		assertTrue(lines.contains(new InfoLine("Boss point", "5 70 5 (Trigger throne)")));
		assertEquals(new InfoLine("Trigger throne", "not set"), lines.getLast());
	}
}
