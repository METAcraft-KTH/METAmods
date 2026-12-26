package se.metacraft.winter_dungeons.core.room;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.Dungeons;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.maze.MazeSetupTest;
import se.metacraft.winter_dungeons.core.rails.RailsSetupTest;
import se.metacraft.winter_dungeons.core.run.RunRooms;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Slots and mazes of different Dungeons (SPEC.md section 16). */
class SlotOverlapTest {
	private static final String OVERWORLD = "minecraft:overworld";

	private final Dungeons dungeons = new Dungeons();
	private final Dungeon winter = dungeons.create("Winter");
	private final Dungeon summer = dungeons.create("Summer");

	/** The fields above may throw. */
	SlotOverlapTest() throws DungeonException {
	}

	private static BlockLocation block(int x, int y, int z) {
		return new BlockLocation(OVERWORLD, x, y, z);
	}

	private static String refusal(Executable action) {
		return assertThrows(DungeonException.class, action).getMessage();
	}

	@BeforeEach
	void setUp() throws DungeonException {
		dungeons.setRoomSlotPos1(winter, Room.RAILS, block(0, 64, 0));
		dungeons.setRoomSlotPos2(winter, Room.RAILS, block(19, 73, 19));
	}

	private void summersSlot(int x) throws DungeonException {
		dungeons.setRoomSlotPos1(summer, Room.BRIDGE, block(x, 64, 0));
		dungeons.setRoomSlotPos2(summer, Room.BRIDGE, block(x + 9, 73, 9));
	}

	private void summersMaze(int x) throws DungeonException {
		dungeons.setMazeCorner(summer, block(x, 66, 0));
	}

	@Test
	void aSlotCantOverlapAnotherDungeonsSlot() throws DungeonException {
		assertEquals("That overlaps Winter's Rails Slot", refusal(() -> summersSlot(15)));
		assertNull(summer.room(Room.BRIDGE).slot());

		summersSlot(20);
		assertNotNull(summer.room(Room.BRIDGE).slot());
	}

	@Test
	void aMazeCantOverlapAnotherDungeonsSlotNorTheOtherWayRound() throws DungeonException {
		assertEquals("That overlaps Winter's Rails Slot", refusal(() -> summersMaze(10)));

		summersMaze(40);
		assertEquals("That overlaps Summer's maze",
				refusal(() -> dungeons.setRoomSlotPos2(winter, Room.RAILS, block(40, 73, 19))));
		assertEquals(block(19, 73, 19), winter.room(Room.RAILS).slotPos2());
		dungeons.setRoomSlotPos2(winter, Room.RAILS, block(39, 73, 19));
	}

	@Test
	void mazesCantOverlapEither() throws DungeonException {
		summersMaze(40);
		assertEquals("That overlaps Summer's maze", refusal(() -> dungeons.setMazeCorner(winter, block(60, 66, 0))));
	}

	@Test
	void theGlobeCountsToo() throws DungeonException {
		summersMaze(40);
		// West of row 0: the globe would stand from x -11 to 39.
		assertEquals("That overlaps Winter's Rails Slot", refusal(() -> dungeons.setMazeStarter(summer, block(30, 66, 5))));
	}

	@Test
	void theyMayLieInOtherDimensions() throws DungeonException {
		dungeons.setRoomSlotPos1(summer, Room.BRIDGE, new BlockLocation("minecraft:the_nether", 0, 64, 0));
		dungeons.setRoomSlotPos2(summer, Room.BRIDGE, new BlockLocation("minecraft:the_nether", 9, 73, 9));
	}

	@Test
	void whatIsTooBigStillHasACornerToBeMoved() throws DungeonException {
		dungeons.setRoomSlotPos1(summer, Room.BRIDGE, block(5000, 64, 5000));
		dungeons.setRoomSlotPos2(summer, Room.BRIDGE, block(9, 73, 9));
		dungeons.setRoomSlotPos1(winter, Room.RAILS, block(1, 64, 0));

		assertEquals("That overlaps Winter's Rails Slot",
				refusal(() -> dungeons.setRoomSlotPos1(summer, Room.BRIDGE, block(0, 64, 0))));
	}

	@Test
	void ofOneDungeonTheyStillCantOverlap() throws DungeonException {
		dungeons.setRoomSlotPos1(winter, Room.BRIDGE, block(10, 64, 10));
		assertEquals("That overlaps the Rails Slot",
				refusal(() -> dungeons.setRoomSlotPos2(winter, Room.BRIDGE, block(20, 70, 20))));
	}

	@Test
	void whatARunsRoomsCoverIsKnown() throws DungeonException {
		MazeSetupTest.setParts(winter);
		RailsSetupTest.setParts(summer);
		RunRooms rooms = RunRooms.of(winter);
		assertEquals(List.of(), rooms.built());

		PlacedVariant placed = summer.room(Room.RAILS).rails().placed().orElseThrow();
		rooms.setVariant(Room.RAILS, placed);
		assertEquals(List.of(placed.slot()), rooms.built());
	}
}
