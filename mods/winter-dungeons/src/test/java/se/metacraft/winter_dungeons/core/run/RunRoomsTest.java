package se.metacraft.winter_dungeons.core.run;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.bridge.BridgeSetupTest;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.maze.MazeSetupTest;
import se.metacraft.winter_dungeons.core.rails.RailsSetupTest;
import se.metacraft.winter_dungeons.core.room.Room;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class RunRoomsTest {
	private static final String OVERWORLD = "minecraft:overworld";

	private static Dungeon with(Room... rooms) throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		for (Room room : rooms) {
			if (room == Room.MAZE) {
				MazeSetupTest.setParts(winter); // with Gate and checkpoint
				continue;
			}
			winter.setRoomGatePos1(room, new BlockLocation(OVERWORLD, room.number(), 64, 0));
			winter.setRoomGatePos2(room, new BlockLocation(OVERWORLD, room.number(), 66, 2));
			winter.setRoomCheckpoint(room, new Point(OVERWORLD, room.number(), 64, 10, 0f, 0f));
			if (room == Room.BRIDGE) {
				BridgeSetupTest.setParts(winter);
			}
			if (room == Room.RAILS) {
				RailsSetupTest.setParts(winter);
			}
		}
		return winter;
	}

	@Test
	void withoutRoomsThereIsNoObjective() {
		RunRooms rooms = RunRooms.of(new Dungeon("Winter"));

		assertEquals(Optional.empty(), rooms.current());
		assertEquals(Optional.empty(), rooms.objective());
	}

	@Test
	void theCurrentRoomIsTheFirstOneNotCleared() throws DungeonException {
		RunRooms rooms = RunRooms.of(with(Room.MAZE, Room.BRIDGE));
		assertEquals(Optional.of(Room.BRIDGE), rooms.current());

		rooms.clear(Room.BRIDGE);
		assertEquals(Optional.of(Room.MAZE), rooms.current());
		assertTrue(rooms.isCleared(Room.BRIDGE));

		rooms.clear(Room.MAZE);
		assertEquals(Optional.empty(), rooms.current());
	}

	@Test
	void clearingOpensTheGateOnce() throws DungeonException {
		RunRooms rooms = RunRooms.of(with(Room.BRIDGE));

		assertEquals(Optional.of(new BlockBox(OVERWORLD, 2, 64, 0, 2, 66, 2)), rooms.clear(Room.BRIDGE));
		assertEquals(Optional.empty(), rooms.clear(Room.BRIDGE));
	}

	@Test
	void aRoomTheRunDoesntHaveCantBeCleared() throws DungeonException {
		RunRooms rooms = RunRooms.of(with(Room.BRIDGE));

		assertEquals(Optional.empty(), rooms.clear(Room.MAZE));
		assertFalse(rooms.has(Room.MAZE));
		assertFalse(rooms.isCleared(Room.MAZE));
	}

	@Test
	void aRoomClearedAheadOfTheCurrentOneIsSkippedLater() throws DungeonException {
		RunRooms rooms = RunRooms.of(with(Room.RAILS, Room.BRIDGE, Room.MAZE));

		rooms.clear(Room.BRIDGE);
		assertEquals(Optional.of(Room.RAILS), rooms.current());

		rooms.clear(Room.RAILS);
		assertEquals(Optional.of(Room.MAZE), rooms.current());
	}

	@Test
	void theObjectiveNamesTheRoomAndCanBeChangedByItsGameplay() throws DungeonException {
		RunRooms rooms = RunRooms.of(with(Room.BRIDGE, Room.MAZE));
		assertEquals(Optional.of("Bridge: Defeat the Evil Snowmen"), rooms.objective());

		rooms.setObjective(Room.MAZE, "Ornaments 0/9");
		rooms.setObjective(Room.BRIDGE, "Solve the jigsaws (1/3)");
		assertEquals(Optional.of("Bridge: Solve the jigsaws (1/3)"), rooms.objective());

		rooms.clear(Room.BRIDGE);
		assertEquals(Optional.of("Maze: Ornaments 0/9"), rooms.objective());
	}

	@Test
	void setupChangesDuringTheRunDontAffectIt() throws DungeonException {
		Dungeon winter = with(Room.BRIDGE);
		RunRooms rooms = RunRooms.of(winter);

		winter.setRoomCheckpoint(Room.BRIDGE, new Point(OVERWORLD, 999, 64, 10, 0f, 0f));
		winter.setRoomGatePos1(Room.BRIDGE, new BlockLocation(OVERWORLD, 5, 64, 0));
		winter.setRoomCheckpoint(Room.MAZE, new Point(OVERWORLD, 1, 64, 10, 0f, 0f));

		assertEquals(Optional.of(new Point(OVERWORLD, 2, 64, 10, 0f, 0f)), rooms.checkpoint(Room.BRIDGE));
		assertEquals(Optional.of(new BlockBox(OVERWORLD, 2, 64, 0, 2, 66, 2)), rooms.clear(Room.BRIDGE));
		assertEquals(Optional.empty(), rooms.checkpoint(Room.MAZE));
	}

	@Test
	void anIncompleteRoomIsNotPartOfTheRun() throws DungeonException {
		Dungeon winter = with(Room.BRIDGE);
		winter.setRoomCheckpoint(Room.RAILS, new Point(OVERWORLD, 1, 64, 10, 0f, 0f));

		RunRooms rooms = RunRooms.of(winter);

		assertEquals(Optional.of(Room.BRIDGE), rooms.current());
		assertEquals(List.of(Room.BRIDGE), rooms.all());
	}
}
