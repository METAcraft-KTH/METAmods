package se.metacraft.winter_dungeons.core.setup;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.Dungeons;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.room.Room;

import java.util.List;

import static se.metacraft.winter_dungeons.core.maze.MazeSetupTest.block;
import static se.metacraft.winter_dungeons.core.maze.MazeSetupTest.box;
import static org.junit.jupiter.api.Assertions.*;

class SelectionTest {
	private final Selection selection = Selection.NONE.withPos1(block(12, 64, 0)).withPos2(block(0, 77, 1));

	@Test
	void saysHowBigItIs() throws DungeonException {
		assertEquals("13 × 14 × 2 (364 blocks)", selection.describe());
		assertEquals(box(0, 64, 0, 12, 77, 1), selection.requireBox());
	}

	@Test
	void saysWhatIsMissing() {
		assertEquals("left-click for pos1, right-click for pos2", Selection.NONE.describe());
		assertEquals("right-click for pos2", Selection.NONE.withPos1(block(0, 0, 0)).describe());
		assertEquals("left-click for pos1", Selection.NONE.withPos2(block(0, 0, 0)).describe());
		assertThrows(DungeonException.class, Selection.NONE.withPos2(block(0, 0, 0))::requireBox);
		Selection two = selection.withPos2(new BlockLocation("minecraft:the_nether", 0, 0, 0));
		assertEquals("in two dimensions", two.describe());
		assertEquals("Your two positions are in different dimensions",
				assertThrows(DungeonException.class, two::requireBox).getMessage());
	}

	@Test
	void growsAndShrinksInOneDirection() throws DungeonException {
		assertEquals(box(0, 64, 0, 12, 87, 1), selection.expand(Selection.Direction.UP, 10).requireBox());
		assertEquals(box(0, 60, 0, 12, 77, 1), selection.expand(Selection.Direction.DOWN, 4).requireBox());
		assertEquals(box(-3, 64, 0, 12, 77, 1), selection.expand(Selection.Direction.WEST, 3).requireBox());
		assertEquals(box(0, 64, 0, 12, 77, 6), selection.expand(Selection.Direction.SOUTH, 5).requireBox());
		assertEquals(box(0, 64, 0, 12, 70, 1), selection.expand(Selection.Direction.UP, -7).requireBox());
		assertEquals(box(5, 64, 0, 12, 77, 1), selection.expand(Selection.Direction.WEST, -5).requireBox());
		assertThrows(DungeonException.class, () -> selection.expand(Selection.Direction.UP, -14));
		assertThrows(DungeonException.class, () -> selection.expand(Selection.Direction.UP, 5000));
		assertThrows(DungeonException.class, () -> Selection.NONE.expand(Selection.Direction.UP, 1));
	}

	@Test
	void isOutlinedWithItsCorners() {
		List<OutlineDot> dots = SetupOutline.selection(selection).dotsNear("minecraft:overworld", 0, 64, 0);
		assertTrue(dots.stream().allMatch(dot -> dot.part() == OutlinePart.SELECTION));
		assertTrue(dots.contains(new OutlineDot(OutlinePart.SELECTION, 13, 78, 2)));
		assertTrue(dots.contains(new OutlineDot(OutlinePart.SELECTION, 1, 78, 1)));
		assertEquals(List.of(), SetupOutline.selection(Selection.NONE).dotsNear("minecraft:overworld", 0, 64, 0));
	}

	@Test
	void aWholeSlotIsSetAtOnceEvenIfACornerAloneWouldBeRefused() throws DungeonException {
		Dungeons dungeons = new Dungeons();
		Dungeon winter = dungeons.create("Winter");
		dungeons.setRoomSlot(winter, Room.RAILS, block(0, 64, 0), block(10, 70, 10));
		dungeons.setRoomSlot(winter, Room.BRIDGE, block(40, 64, 0), block(50, 70, 10));
		// From one side of the other Slot to the other side.
		dungeons.setRoomSlot(winter, Room.RAILS, block(60, 64, 0), block(70, 70, 10));
		assertEquals(box(60, 64, 0, 70, 70, 10), winter.room(Room.RAILS).slot());
		assertThrows(DungeonException.class, () -> dungeons.setRoomSlot(winter, Room.RAILS, block(45, 64, 0), block(70, 70, 10)));
		assertEquals(box(60, 64, 0, 70, 70, 10), winter.room(Room.RAILS).slot());
	}
}
