package se.metacraft.winter_dungeons.core.dungeon;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.boss.ArenaDesign;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.loot.LootTurns;
import se.metacraft.winter_dungeons.core.maze.MazeGeometry;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomSettings;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The Dungeon in the Snowy Valley dimension (SPEC.md section 18). */
class ValleyLayoutTest {
	private static final String VALLEY = ValleyLayout.DIMENSION;

	private static Dungeon withOwnParts() {
		Dungeon winter = new Dungeon("Winter");
		winter.setQueuePos1(new BlockLocation("minecraft:overworld", 0, 64, 0));
		winter.setQueuePos2(new BlockLocation("minecraft:overworld", 4, 66, 4));
		winter.setExit(new Point("minecraft:overworld", -10, 64, -10, 0f, 0f));
		winter.setBoard(new BlockLocation("minecraft:overworld", 2, 64, -2));
		return winter;
	}

	@Test
	void theGlobesFarDoorwayIsAtTheEndOfTheCastlesHall() {
		MazeGeometry maze = ValleyLayout.bundled().maze();
		MazeGeometry.GlobePlace globe = maze.globe(ValleyLayout.bundled().starter());

		assertEquals(ValleyLayout.HALL_END, globe.farDoorway());
		assertEquals(new BlockLocation(VALLEY, -73, 92, -435), maze.corner());
		// The hall runs north into the globe; the grid lies north of the globe.
		assertTrue(globe.box().maxZ() == ValleyLayout.HALL_END.z());
		assertTrue(maze.grid().maxZ() < globe.box().minZ());
	}

	@Test
	void theArenasPorchMeetsTheMazesExit() {
		ValleyLayout layout = ValleyLayout.bundled();
		MazeGeometry maze = layout.maze();
		MazeGeometry.ArenaPlace arena = maze.arena(layout.exit(), ArenaDesign.bundled());
		BlockLocation seam = maze.seam(layout.exit());

		assertEquals(new BlockLocation(VALLEY, seam.x(), seam.y(), seam.z() - 1), arena.porch());
		assertFalse(arena.box().intersects(maze.grid()));
		BlockLocation middle = arena.middle();
		assertTrue(arena.box().contains(VALLEY, middle.x(), middle.y(), middle.z()));
		assertEquals(seam.y() - ArenaDesign.bundled().porch().y() + ArenaDesign.bundled().middle().y(), arena.middle().y());
	}

	@Test
	void itSetsUpEveryRoomAndTheBoss() throws DungeonException {
		Dungeon winter = withOwnParts();
		Dungeons dungeons = new Dungeons();
		dungeons.add(winter);

		List<String> notes = dungeons.applyValley(winter, ValleyLayout.bundled());

		assertEquals(List.of(), notes);
		assertEquals(List.of(Room.RAILS, Room.MAZE), winter.rooms());
		assertEquals(List.of(), winter.missingParts());
		assertEquals(VALLEY, winter.start().dimension());
		assertEquals(ValleyLayout.ARENA_TRIGGER, winter.bossPoint().trigger());
		BlockBox arena = winter.room(Room.MAZE).maze().arenaBox();
		assertTrue(arena.contains(winter.bossPoint().position()));
		assertTrue(winter.trigger(ValleyLayout.ARENA_TRIGGER).orElseThrow().box().contains(winter.bossPoint().position()));
		assertTrue(winter.room(Room.MAZE).maze().globeBox().contains(winter.room(Room.MAZE).checkpoint()));
		BlockBox railsArea = winter.room(Room.RAILS).rails().area();
		assertTrue(railsArea.contains(winter.start()));
		assertFalse(winter.room(Room.RAILS).gate().intersects(railsArea), "the ice wall's gate stays as it is");
		assertEquals(Room.RAILS, Room.values()[0]);
	}

	@Test
	void theBridgeHasNoPlaceInTheValley() throws DungeonException {
		Dungeon winter = withOwnParts();
		winter.setRoomGatePos1(Room.BRIDGE, new BlockLocation("minecraft:overworld", 1, 64, 1));

		List<String> notes = new Dungeons().applyValley(winter, ValleyLayout.bundled());

		assertFalse(winter.rooms().contains(Room.BRIDGE));
		assertEquals(1, notes.size());
	}

	@Test
	void itCanBeAppliedAgain() throws DungeonException {
		Dungeon winter = withOwnParts();
		Dungeons dungeons = new Dungeons();
		dungeons.add(winter);
		dungeons.applyValley(winter, ValleyLayout.bundled());
		RoomSettings maze = winter.room(Room.MAZE);

		dungeons.applyValley(winter, ValleyLayout.bundled());

		assertEquals(maze, winter.room(Room.MAZE));
		assertEquals(List.of(), winter.missingParts());
	}

	@Test
	void anotherDungeonCantHaveItToo() throws DungeonException {
		Dungeons dungeons = new Dungeons();
		Dungeon winter = withOwnParts();
		dungeons.add(winter);
		dungeons.applyValley(winter, ValleyLayout.bundled());
		Dungeon summer = dungeons.create("Summer");

		assertThrows(DungeonException.class, () -> dungeons.applyValley(summer, ValleyLayout.bundled()));
		assertEquals(List.of(), summer.rooms());
		assertNull(summer.start());
	}

	@Test
	void theLootCeremonyIsInTheArena() {
		ValleyLayout layout = ValleyLayout.bundled();
		MazeGeometry.ArenaPlace arena = layout.maze().arena(layout.exit(), ArenaDesign.bundled());

		assertEquals(LootTurns.CHESTS, ValleyLayout.LOOT_CHESTS.size());
		for (BlockLocation chest : ValleyLayout.LOOT_CHESTS) {
			assertTrue(arena.box().contains(VALLEY, chest.x(), chest.y(), chest.z()));
			Point chooser = ValleyLayout.LOOT_CHOOSER;
			// From the eyes to the nearest edge; a chest is 14/16 wide and high.
			double aside = Math.max(0, Math.abs(chooser.x() - chest.x() - 0.5) - 0.4375);
			double ahead = Math.max(0, Math.abs(chooser.z() - chest.z() - 0.5) - 0.4375);
			double up = chooser.y() + 1.62 - chest.y() - 0.875;
			assertTrue(Math.sqrt(aside * aside + ahead * ahead + up * up) < 4.5, "within reach");
		}
		assertTrue(arena.box().contains(ValleyLayout.LOOT_CHOOSER));
		assertTrue(arena.box().contains(ValleyLayout.LOOT_CAMERA));
	}

	@Test
	void theMazeHasARoofThatTouchesNothingElse() {
		ValleyLayout layout = ValleyLayout.bundled();
		MazeGeometry maze = layout.maze();
		BlockBox roof = ValleyLayout.mazeRoof(maze.grid()).orElseThrow();

		assertEquals(maze.grid().maxY() + 4, roof.minY());
		assertEquals(roof.minY(), roof.maxY());
		assertFalse(roof.intersects(maze.globe(layout.starter()).box()));
		assertFalse(roof.intersects(maze.arena(layout.exit(), ArenaDesign.bundled()).box()));
		assertTrue(ValleyLayout.mazeRoof(new BlockBox("minecraft:overworld", 0, 0, 0, 1, 1, 1)).isEmpty());
	}
}
