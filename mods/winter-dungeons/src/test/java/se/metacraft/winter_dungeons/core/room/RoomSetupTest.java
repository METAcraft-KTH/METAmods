package se.metacraft.winter_dungeons.core.room;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.metacraft.winter_dungeons.core.bridge.BridgeSetupTest;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.DungeonStore;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.InfoLine;
import se.metacraft.winter_dungeons.core.setup.OutlineDot;
import se.metacraft.winter_dungeons.core.setup.OutlinePart;
import se.metacraft.winter_dungeons.core.setup.SetupOutline;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RoomSetupTest {
	private static final String OVERWORLD = "minecraft:overworld";

	@TempDir
	Path dir;

	private static BlockLocation block(int x, int y, int z) {
		return new BlockLocation(OVERWORLD, x, y, z);
	}

	private static Point at(double x, double y, double z) {
		return new Point(OVERWORLD, x, y, z, 90f, 0f);
	}

	private static Dungeon complete() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setQueuePos1(block(0, 64, 0));
		winter.setQueuePos2(block(4, 66, 4));
		winter.setStart(at(100, 64, 100));
		winter.setExit(at(-10, 64, -10));
		winter.setBoard(block(2, 64, -2));
		winter.setBossPoint("start", at(110, 64, 110));
		return winter;
	}

	private static void setUp(Dungeon dungeon, Room room) throws DungeonException {
		dungeon.setRoomGatePos1(room, block(10, 64, 0));
		dungeon.setRoomGatePos2(room, block(10, 67, 3));
		dungeon.setRoomCheckpoint(room, at(5.5, 64, 1.5));
		if (room == Room.BRIDGE) {
			BridgeSetupTest.setParts(dungeon);
		}
	}

	@Test
	void roomsComeInSpecOrder() {
		assertEquals(List.of("Rails", "Bridge", "Maze"),
				List.of(Room.values()).stream().map(Room::displayName).toList());
	}

	@Test
	void dungeonWithoutRoomsIsCompleteAndSaysNothingAboutRooms() throws DungeonException {
		Dungeon winter = complete();

		assertEquals(List.of(), winter.missingParts());
		assertEquals(List.of(), winter.rooms());
		assertTrue(DungeonInfo.describe(winter).stream().noneMatch(l -> l.label().contains("Room")));
	}

	@Test
	void partlySetRoomIsListedAsMissing() throws DungeonException {
		Dungeon winter = complete();
		winter.setRoomGatePos1(Room.MAZE, block(0, 64, 0));
		winter.setRoomCheckpoint(Room.RAILS, at(0, 64, 0));

		DungeonException e = assertThrows(DungeonException.class, winter::open);

		assertEquals("Winter is missing: Rails Gate, Rails area, Rails cart start, Rails gate end, Rails entrance, Maze Gate,"
				+ " Maze checkpoint, Maze corner, "
				+ "Maze starter (the globe's edge), Maze exit", e.getMessage());
	}

	@Test
	void fullySetRoomIsComplete() throws DungeonException {
		Dungeon winter = complete();
		setUp(winter, Room.BRIDGE);

		assertEquals(List.of(), winter.missingParts());
		assertEquals(List.of(Room.BRIDGE), winter.rooms());
		assertEquals(new BlockBox(OVERWORLD, 10, 64, 0, 10, 67, 3), winter.room(Room.BRIDGE).gate());
	}

	@Test
	void gateWithCornersInDifferentDimensionsIsMissing() throws DungeonException {
		Dungeon winter = complete();
		setUp(winter, Room.BRIDGE);
		winter.setRoomGatePos2(Room.BRIDGE, new BlockLocation("minecraft:the_nether", 10, 67, 3));

		assertEquals(List.of("Bridge Gate"), winter.missingParts());
	}

	@Test
	void aHugeGateIsRefusedAndTheOldCornerKept() throws DungeonException {
		Dungeon winter = complete();
		setUp(winter, Room.BRIDGE);

		DungeonException e = assertThrows(DungeonException.class,
				() -> winter.setRoomGatePos2(Room.BRIDGE, block(109, 163, 99)));

		assertEquals("That Gate would have 1000000 blocks (at most 32768)", e.getMessage());
		assertEquals(block(10, 67, 3), winter.room(Room.BRIDGE).gatePos2());
	}

	@Test
	void gateCornersAsFarApartAsTheWorldDontOverflowTheSizeCheck() throws DungeonException {
		Dungeon winter = complete();
		winter.setRoomGatePos1(Room.BRIDGE, block(-30_000_000, -64, -30_000_000));

		assertThrows(DungeonException.class,
				() -> winter.setRoomGatePos2(Room.BRIDGE, block(30_000_000, 320, 30_000_000)));
	}

	@Test
	void removedRoomIsAsIfNeverSet() throws DungeonException {
		Dungeon winter = complete();
		winter.setRoomGatePos1(Room.MAZE, block(0, 64, 0));

		winter.removeRoom(Room.MAZE);

		assertEquals(List.of(), winter.missingParts());
		assertEquals("Winter has no Maze Room",
				assertThrows(DungeonException.class, () -> winter.removeRoom(Room.MAZE)).getMessage());
	}

	@Test
	void roomsAreSavedAndLoadedPartlySetOnesToo() throws DungeonException {
		Dungeon winter = complete();
		setUp(winter, Room.RAILS);
		winter.setRoomGatePos2(Room.BRIDGE, block(1, 2, 3));
		new DungeonStore(dir).save(winter);

		Dungeon back = new DungeonStore(dir).loadAll().dungeons().getFirst();

		assertEquals(winter.room(Room.RAILS), back.room(Room.RAILS));
		assertEquals(new RoomSettings(null, block(1, 2, 3), null), back.room(Room.BRIDGE));
		assertEquals(List.of(Room.RAILS, Room.BRIDGE), back.rooms());
	}

	@Test
	void fileFromBeforeRoomsLoadsWithoutRooms() throws Exception {
		Files.writeString(dir.resolve("Winter.json"), "{\"formatVersion\": 1, \"name\": \"Winter\", \"open\": true}");

		DungeonStore.LoadResult loaded = new DungeonStore(dir).loadAll();

		assertEquals(List.of(), loaded.problems());
		assertEquals(List.of(), loaded.dungeons().getFirst().rooms());
	}

	@Test
	void infoListsTheSetRooms() throws DungeonException {
		Dungeon winter = complete();
		setUp(winter, Room.RAILS);
		winter.setRoomCheckpoint(Room.MAZE, at(7.5, 70, 8.5));

		List<InfoLine> lines = DungeonInfo.describe(winter);

		assertTrue(lines.contains(new InfoLine("Room 1 Rails", "Gate 10 64 0 to 10 67 3, checkpoint 5 64 1")),
				lines.toString());
		assertTrue(lines.contains(new InfoLine("Room 3 Maze", "Gate not set, checkpoint 7 70 8")), lines.toString());
	}

	@Test
	void showDrawsGatesAndCheckpoints() throws DungeonException {
		Dungeon winter = complete();
		setUp(winter, Room.RAILS);

		List<OutlineDot> dots = SetupOutline.of(winter).dotsNear(OVERWORLD, 8, 64, 1);

		assertTrue(dots.contains(new OutlineDot(OutlinePart.GATE, 11, 68, 4)));
		assertTrue(dots.contains(new OutlineDot(OutlinePart.CHECKPOINT, 5.5, 64, 1.5)));
	}
}
