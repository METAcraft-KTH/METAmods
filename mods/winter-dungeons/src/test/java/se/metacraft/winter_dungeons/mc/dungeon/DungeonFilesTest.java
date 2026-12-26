package se.metacraft.winter_dungeons.mc.dungeon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.Dungeons;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.maze.MazePlaces;
import se.metacraft.winter_dungeons.core.maze.MazeSettings;
import se.metacraft.winter_dungeons.core.rails.RailsMarkers;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomSettings;
import se.metacraft.winter_dungeons.core.util.ColourSchemes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.*;

/** Dungeon files on servers must keep loading, whatever wrote them. */
class DungeonFilesTest {
	private static final Path FILES = Path.of("src/test/resources/dungeon-files");
	private static final String VALLEY = "dungeons:snowy_valley";

	@TempDir
	Path dir;

	private static BlockLocation block(int x, int y, int z) {
		return new BlockLocation(VALLEY, x, y, z);
	}

	private static Point at(double x, double y, double z) {
		return new Point(VALLEY, x, y, z, 90.5f, -12.25f);
	}

	/** Something in every field there is. */
	private static Dungeon full() throws DungeonException {
		Dungeon full = new Dungeon("Full");
		full.setBaseTimeMinutes(25);
		full.setMaxPlayers(OptionalInt.of(6));
		full.setScheme("christmas", ColourSchemes.shipped());
		full.setDisplayName("Krampus' Lair");
		full.setQueuePos1(block(1, 64, 1));
		full.setQueuePos2(block(5, 68, 5));
		full.setStart(at(0.5, 64, 0.5));
		full.setExit(new Point("minecraft:overworld", 100.25, 70, -3.5, 0f, 0f));
		full.setBoard(block(7, 64, 7));
		full.setTriggerPos1("Hall", block(10, 64, 10));
		full.setTriggerPos2("Hall", block(14, 68, 14));
		full.setTriggerPos1("half", block(20, 64, 20));
		full.addSpawnPoint("Hall", "minecraft:zombie", 3, at(11.5, 64, 11.5));
		full.addSpawnPoint("start", "minecraft:husk", 1, at(12.5, 64, 12.5));
		full.addSpawnPoint("start", "minecraft:skeleton", 2, at(13.5, 64, 13.5));
		full.removeSpawnPoint(2);
		full.setBossPoint("Hall", at(12, 64, 12));

		full.setRoomGatePos1(Room.RAILS, block(200, 64, 200));
		full.setRoomGatePos2(Room.RAILS, block(202, 67, 200));
		full.setRoomCheckpoint(Room.RAILS, at(201, 64, 205));
		full.setRailsArea(block(210, 60, 210), block(260, 80, 260));
		full.setRailsMarkers(m -> RailsMarkers.cartStart(m, block(211, 64, 211), Side.EAST));
		full.setRailsMarkers(m -> RailsMarkers.station(m, 1, block(220, 64, 220)));
		full.setRailsMarkers(m -> RailsMarkers.entrance(m, at(212, 64, 212)));

		for (int snowman = 1; snowman <= 3; snowman++) {
			full.setBridgeSnowman(snowman, at(300 + snowman, 64, 300));
		}
		full.setBridgeFarPos1(block(310, 64, 310));
		full.setBridgeFarPos2(block(315, 70, 315));
		full.setBridgeBoundsPos1(block(290, 40, 290));
		full.setBridgeBoundsPos2(block(320, 80, 320));
		full.addJigsaw(at(330.5, 64, 330.5));
		full.addJigsaw(at(330.5, 64, 350.5));
		full.setFinalJigsaw(at(330.5, 64, 370.5));
		full.addBridgePresent(at(305.5, 64, 305.5));

		full.setMazeCorner(block(1000, 66, 1000));
		full.setMazeStarter(block(990, 66, 1080));
		full.setMazeExit(block(1170, 66, 1080));
		full.addMazeMob("minecraft:stray", 5, type -> Optional.of(new MazePlaces.MobSize(0.6, 1.99)));
		full.setMazeMobCount(40);
		new Dungeons().setMazeArena(full, true);
		full.setRoomSlotPos1(Room.MAZE, block(400, 64, 400));
		full.setRoomSlotPos2(Room.MAZE, block(404, 66, 404));
		full.setVariantPos1(Room.MAZE, "Caves", block(500, 64, 500));
		full.setVariantPos2(Room.MAZE, "Caves", block(504, 66, 504));
		full.setVariantMarkers(Room.MAZE, "Caves", m -> RailsMarkers.cartStart(m, block(501, 64, 501), Side.NORTH));
		full.saveVariant(Room.MAZE, "Caves", 1_765_000_000_123L);
		full.setVariantPos1(Room.MAZE, "unsaved", block(600, 64, 600));
		return full;
	}

	private Dungeon load(String file) throws Exception {
		Files.copy(FILES.resolve(file), dir.resolve(file));
		DungeonStore.LoadResult loaded = new DungeonStore(dir).loadAll();
		assertEquals(List.of(), loaded.problems());
		return loaded.dungeons().getFirst();
	}

	private static void assertSame(Dungeon expected, Dungeon actual) {
		assertEquals(expected.name(), actual.name());
		assertEquals(expected.isOpen(), actual.isOpen());
		assertEquals(expected.baseTimeMinutes(), actual.baseTimeMinutes());
		assertEquals(expected.maxPlayers(), actual.maxPlayers());
		assertEquals(expected.scheme(), actual.scheme());
		assertEquals(expected.customDisplayName(), actual.customDisplayName());
		assertEquals(expected.queuePos1(), actual.queuePos1());
		assertEquals(expected.queuePos2(), actual.queuePos2());
		assertEquals(expected.start(), actual.start());
		assertEquals(expected.exit(), actual.exit());
		assertEquals(expected.board(), actual.board());
		assertEquals(expected.triggers(), actual.triggers());
		assertEquals(expected.spawnPoints(), actual.spawnPoints());
		assertEquals(expected.bossPoint(), actual.bossPoint());
		assertEquals(expected.rooms(), actual.rooms());
		for (Room room : Room.values()) {
			assertEquals(expected.room(room), actual.room(room));
		}
	}

	/** Full.json was written before the files were read and written with codecs. */
	@Test
	void aFileFromBeforeTheCodecsLoads() throws Exception {
		assertSame(full(), load("Full.json"));
	}

	@Test
	void everythingIsSavedAndLoadedBack() throws Exception {
		new DungeonStore(dir).save(full());

		DungeonStore.LoadResult loaded = new DungeonStore(dir).loadAll();

		assertEquals(List.of(), loaded.problems());
		assertSame(full(), loaded.dungeons().getFirst());
	}

	/** Left out keys, {@code null}s, no dimension, a Room there no longer is, and a maze that only keeps its mobs. */
	@Test
	void anOldFileLoads() throws Exception {
		Dungeon old = load("Old.json");

		assertTrue(old.isOpen());
		assertEquals(Dungeon.DEFAULT_BASE_TIME_MINUTES, old.baseTimeMinutes());
		assertEquals(OptionalInt.empty(), old.maxPlayers());
		assertEquals(ColourSchemes.DEFAULT, old.scheme());
		assertEquals(new Point("minecraft:overworld", 1.5, 64, -2.5, 0f, 0f), old.start());
		assertEquals(List.of(), old.spawnPoints());
		assertNull(old.bossPoint());
		assertEquals(List.of(Room.MAZE), old.rooms());
		RoomSettings room = old.room(Room.MAZE);
		assertEquals(new BlockLocation("minecraft:overworld", 1, 2, 3), room.gatePos1());
		assertEquals(new MazeSettings(null, null, null, List.of(new MazeSettings.MobEntry("minecraft:zombie", 1),
				new MazeSettings.MobEntry("minecraft:husk", 1)), MazeSettings.DEFAULT_MOB_COUNT, false), room.maze());
	}

	@Test
	void aFileWithAValueThatIsRefusedIsReported() throws Exception {
		Files.writeString(dir.resolve("A.json"), "{\"name\": \"A\", \"baseTimeMinutes\": 0}");
		Files.writeString(dir.resolve("B.json"), "{\"name\": \"B\", \"maxPlayers\": 0}");
		Files.writeString(dir.resolve("C.json"), "{\"name\": \"C\", \"displayName\": \" \"}");
		Files.writeString(dir.resolve("D.json"), "{\"name\": \"D\", \"rooms\": {\"bridge\": {\"bridge\": {\"snowmen\":"
				+ " {\"4\": {\"x\": 1, \"y\": 2, \"z\": 3}}}}}}");
		Files.writeString(dir.resolve("E.json"), "{\"open\": true}");
		Files.writeString(dir.resolve("F.json"), "");

		DungeonStore.LoadResult loaded = new DungeonStore(dir).loadAll();

		assertEquals(List.of(), loaded.dungeons());
		assertEquals(6, loaded.problems().size());
		assertEquals("A.json: Time limit must be at least 1 minute", loaded.problems().getFirst());
	}

	/** Each of these used to load and then throw while the server ticked. */
	@Test
	void unusableMarkersAreReported() throws Exception {
		String at = "\"pos1\": {\"x\": 1, \"y\": 2, \"z\": 3}";
		String point = "\"point\": {\"x\": 1, \"y\": 2, \"z\": 3}";
		List<String> markers = List.of("{\"kind\": \"cart start\", " + at + "}",
				"{\"kind\": \"cart start\", " + at + ", \"data\": {\"facing\": \"up\"}}", "{\"kind\": \"station\"}",
				"{\"kind\": \"entrance\", " + at + "}", "{\"kind\": \"trigger\", " + at + "}",
				"{\"kind\": \"spawn point\", " + point + ", \"data\": {\"trigger\": \"start\", \"type\": \"minecraft:husk\","
						+ " \"count\": \"many\"}}");
		for (String marker : markers) {
			Files.writeString(dir.resolve("A.json"), "{\"name\": \"A\", \"rooms\": {\"rails\": {\"rails\": {\"markers\": ["
					+ marker + "]}}}}");

			DungeonStore.LoadResult loaded = new DungeonStore(dir).loadAll();

			assertEquals(List.of(), loaded.dungeons(), marker);
			assertTrue(loaded.problems().getFirst().contains("needs"), loaded.problems().toString());
		}
	}
}
