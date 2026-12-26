package se.metacraft.winter_dungeons.core.setup;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.board.BoardUse;
import se.metacraft.winter_dungeons.core.board.DifficultyBoard;
import se.metacraft.winter_dungeons.core.bridge.BridgeSetupTest;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.maze.MazeSetupTest;
import se.metacraft.winter_dungeons.core.rails.RailsMarkers;
import se.metacraft.winter_dungeons.core.rails.RailsSetupTest;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomsConfig;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** An open Dungeon with a Room that became incomplete (SPEC.md section 16, Overview). */
class IncompleteRoomsTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private static final UUID ALEX = new UUID(0, 1);
	private static final UUID SAM = new UUID(0, 2);

	private static Point at(double x, double y, double z) {
		return new Point(OVERWORLD, x, y, z, 0f, 0f);
	}

	private static BlockLocation block(int x, int y, int z) {
		return new BlockLocation(OVERWORLD, x, y, z);
	}

	private static Dungeon open() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setQueuePos1(block(0, 64, 0));
		winter.setQueuePos2(block(4, 66, 4));
		winter.setStart(at(100, 64, 100));
		winter.setExit(at(-10, 64, -10));
		winter.setBoard(block(2, 64, -2));
		winter.setBossPoint("start", at(110, 64, 110));
		winter.open();
		return winter;
	}

	private static Dungeon openWithRails() throws DungeonException {
		Dungeon winter = open();
		winter.setRoomGatePos1(Room.RAILS, block(10, 64, 0));
		winter.setRoomGatePos2(Room.RAILS, block(10, 67, 3));
		winter.setRoomCheckpoint(Room.RAILS, at(5, 64, 1));
		RailsSetupTest.setParts(winter);
		return winter;
	}

	@Test
	void aDungeonWithCompleteRoomsLetsPlayersIn() throws DungeonException {
		assertTrue(openWithRails().letsPlayersIn());
		assertTrue(open().letsPlayersIn());
		assertFalse(new Dungeon("Summer").letsPlayersIn());
	}

	@Test
	void anIncompleteRoomClosesItToPlayersUntilItIsCompleteAgain() throws DungeonException {
		Dungeon winter = openWithRails();

		winter.setRailsArea(block(100, 64, 100), block(110, 73, 119));
		assertFalse(winter.letsPlayersIn());
		assertTrue(winter.isOpen());
		assertEquals(List.of("Rails gate end in the area"), winter.missingRoomParts());

		winter.setRailsArea(block(100, 64, 100), block(119, 73, 119));
		assertTrue(winter.letsPlayersIn());

		winter.setRailsMarkers(m -> m.without(RailsMarkers.GATE_END));
		assertFalse(winter.letsPlayersIn());
		winter.removeRoom(Room.RAILS);
		assertTrue(winter.letsPlayersIn());
	}

	@Test
	void onlyRoomsCount() throws DungeonException {
		Dungeon winter = openWithRails();
		winter.setExit(null);

		assertTrue(winter.letsPlayersIn(), "as before there were Rooms");
		assertEquals(List.of("Exit Point"), winter.missingParts());
	}

	@Test
	void tooFewPresentSpotsAloneDontCount() throws DungeonException {
		Dungeon winter = openWithRails();
		MazeSetupTest.setParts(winter);
		winter.setRoomGatePos1(Room.BRIDGE, block(20, 64, 0));
		winter.setRoomGatePos2(Room.BRIDGE, block(20, 67, 3));
		winter.setRoomCheckpoint(Room.BRIDGE, at(5, 64, 1));
		BridgeSetupTest.setParts(winter);

		assertEquals(List.of("Bridge present spots (0 of 4)"), winter.missingParts(RoomsConfig.defaults()));
		assertTrue(winter.letsPlayersIn());
	}

	@Test
	void theBoardSaysItIsClosed() throws DungeonException {
		Dungeon winter = openWithRails();
		winter.setRailsMarkers(m -> m.without(RailsMarkers.GATE_END));

		assertEquals(Optional.of(DifficultyBoard.Refusal.CLOSED),
				new DifficultyBoard().refusal(winter, new BoardUse("Alex", false, true)));
	}

	@Test
	void infoAndListSayWhy() throws DungeonException {
		Dungeon winter = openWithRails();
		assertEquals("open", DungeonInfo.status(winter));
		winter.setRailsMarkers(m -> m.without(RailsMarkers.GATE_END));

		assertEquals("open, but closed to players (incomplete)", DungeonInfo.status(winter));
		assertEquals(new InfoLine("Status", "open, but closed to players (incomplete), running (1:00 left)"),
				DungeonInfo.describe(winter, OptionalLong.of(1200)).getFirst());
		assertEquals(new InfoLine("Missing", "Rails gate end"), DungeonInfo.describe(winter).get(1));
		winter.close();
		assertEquals("closed", DungeonInfo.status(winter));
	}

	@Test
	void everyOpIsToldOnce() throws DungeonException {
		Dungeon winter = openWithRails();
		IncompleteRooms notices = new IncompleteRooms();
		assertEquals(Set.of(), notices.toTell(winter, List.of(ALEX)));

		winter.setRailsMarkers(m -> m.without(RailsMarkers.GATE_END));
		assertEquals(Set.of(ALEX), notices.toTell(winter, List.of(ALEX)));
		assertEquals(Set.of(), notices.toTell(winter, List.of(ALEX)));
		winter.removeRoom(Room.RAILS);
		winter.setRoomCheckpoint(Room.MAZE, at(5, 64, 1));
		assertEquals(Set.of(SAM), notices.toTell(winter, List.of(ALEX, SAM)), "Sam came online later");
		assertEquals("Winter is closed to players until it is complete again. Missing: Rails Variant",
				IncompleteRooms.notice("Winter", List.of("Rails Variant")));
	}

	@Test
	void theyAreToldAgainWhenItHappensAgain() throws DungeonException {
		Dungeon winter = openWithRails();
		IncompleteRooms notices = new IncompleteRooms();
		winter.setRailsArea(block(100, 64, 100), block(110, 73, 119));
		notices.toTell(winter, List.of(ALEX));
		winter.setRailsArea(block(100, 64, 100), block(119, 73, 119));
		assertEquals(Set.of(), notices.toTell(winter, List.of(ALEX)));

		winter.setRailsArea(block(100, 64, 100), block(110, 73, 119));
		assertEquals(Set.of(ALEX), notices.toTell(winter, List.of(ALEX)));
	}

	@Test
	void nobodyIsToldAboutAClosedOne() throws DungeonException {
		Dungeon winter = openWithRails();
		winter.setRailsMarkers(m -> m.without(RailsMarkers.GATE_END));
		winter.close();

		assertEquals(Set.of(), new IncompleteRooms().toTell(winter, List.of(ALEX)));
	}
}
