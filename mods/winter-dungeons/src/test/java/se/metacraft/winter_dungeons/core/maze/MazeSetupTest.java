package se.metacraft.winter_dungeons.core.maze;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.DungeonJson;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.setup.InfoLine;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Setting up the maze of the user's pieces (SPEC.md section 16, Room 4). */
public class MazeSetupTest {
	static final String OVERWORLD = "minecraft:overworld";

	private final Dungeon winter = new Dungeon("Winter");

	public static BlockLocation block(int x, int y, int z) {
		return new BlockLocation(OVERWORLD, x, y, z);
	}

	public static BlockBox box(int x0, int y0, int z0, int x1, int y1, int z1) {
		return BlockBox.of(block(x0, y0, z0), block(x1, y1, z1));
	}

	private static Point at(double x, double y, double z) {
		return new Point(OVERWORLD, x, y, z, 0f, 0f);
	}

	/**
	 * The grid from (5000, 64, 5000) to (5160, 76, 5160), the globe west of row 8, the exit east of row 8, Gate and
	 * checkpoint in the globe.
	 */
	public static void setParts(Dungeon dungeon) throws DungeonException {
		dungeon.setMazeCorner(block(5000, 66, 5000));
		dungeon.setMazeStarter(block(4990, 66, 5085));
		dungeon.setMazeExit(block(5170, 66, 5085));
		BlockBox globe = dungeon.room(Room.MAZE).maze().globeBox();
		dungeon.setRoomCheckpoint(Room.MAZE, at((globe.minX() + globe.maxX()) / 2.0, globe.minY() + 7, globe.minZ() + 2.5));
	}

	private List<String> missing() {
		return winter.room(Room.MAZE).missing(Room.MAZE);
	}

	@Test
	void theCornerIsWhereTheAdminStandsOnTheFloor() throws DungeonException {
		winter.setMazeCorner(block(5000, 66, 5000));

		assertEquals(box(5000, 64, 5000, 5160, 76, 5160), winter.mazeBox().orElseThrow());
	}

	@Test
	void everythingIsListedAsMissingAtFirst() {
		assertEquals(List.of("Gate", "checkpoint", "corner", "starter (the globe's edge)", "exit"), missing());
	}

	@Test
	void setUpCompletely() throws DungeonException {
		setParts(winter);

		assertEquals(List.of(), missing());
		MazeSettings maze = winter.room(Room.MAZE).maze();
		assertEquals(new MazeEdge(Side.WEST, 8), maze.starter());
		assertEquals(new MazeEdge(Side.EAST, 8), maze.exit());
		// The exit's door is the Gate: 3 wide, 4 high, in the east edge cell's outer row.
		assertEquals(box(5159, 66, 5084, 5159, 69, 5086), maze.door());
		assertEquals(maze.door(), winter.room(Room.MAZE).gate());
	}

	@Test
	void theGlobeStandsOutsideTheGridWithItsDoorAtTheEdgesDoorway() throws DungeonException {
		setParts(winter);
		MazeSettings maze = winter.room(Room.MAZE).maze();
		BlockBox globe = maze.globeBox();

		assertEquals(4999, globe.maxX());
		assertEquals(5085 - 24, globe.minZ());
		assertEquals(64 - 5, globe.minY());
		assertTrue(globe.contains(maze.tree()));
	}

	@Test
	void aMovedExitTakesTheGateAlongButNotOneSetByHandThatCoversItsDoor() throws DungeonException {
		setParts(winter);
		winter.setMazeExit(block(5085, 66, 5170));
		assertEquals(winter.room(Room.MAZE).maze().door(), winter.room(Room.MAZE).gate());

		// One block wider than the door: kept.
		winter.setRoomGatePos1(Room.MAZE, block(5083, 66, 5159));
		winter.setMazeExit(block(5085, 66, 5171));
		assertEquals(block(5083, 66, 5159), winter.room(Room.MAZE).gatePos1());

		// It doesn't cover the east exit's door: moved.
		winter.setMazeExit(block(5170, 66, 5085));
		assertEquals(winter.room(Room.MAZE).maze().door(), winter.room(Room.MAZE).gate());
	}

	@Test
	void aGateLeftFromAnOldMazeMovesToTheExit() throws DungeonException {
		winter.setRoomGatePos1(Room.MAZE, block(124, 78, -52));
		winter.setRoomGatePos2(Room.MAZE, block(126, 81, -52));
		setParts(winter);

		assertEquals(winter.room(Room.MAZE).maze().door(), winter.room(Room.MAZE).gate());
	}

	@Test
	void theGlobeAndTheExitNeedDifferentEdges() throws DungeonException {
		setParts(winter);
		DungeonException e = assertThrows(DungeonException.class, () -> winter.setMazeExit(block(4990, 66, 5085)));
		assertEquals("The globe is at west 8 - stand nearer another edge cell", e.getMessage());
	}

	@Test
	void edgesNeedTheCorner() {
		assertThrows(DungeonException.class, () -> winter.setMazeStarter(block(0, 0, 0)));
	}

	@Test
	void theCheckpointMustBeInTheGlobe() throws DungeonException {
		setParts(winter);
		winter.setRoomCheckpoint(Room.MAZE, at(5080.5, 66, 5080.5));

		assertEquals(List.of("checkpoint in the globe"), missing());
	}

	@Test
	void aSlotCantOverlapTheGridOrTheGlobe() throws DungeonException {
		setParts(winter);
		winter.setRoomSlotPos1(Room.RAILS, block(4980, 64, 5080));
		DungeonException e = assertThrows(DungeonException.class,
				() -> winter.setRoomSlotPos2(Room.RAILS, block(4985, 66, 5085)));
		assertEquals("That overlaps the maze's globe", e.getMessage());
	}

	@Test
	void savedAndReadBack() throws DungeonException {
		setParts(winter);
		winter.setMazeMobCount(7);

		Dungeon read = DungeonJson.fromJson(DungeonJson.toJson(winter));

		assertEquals(winter.room(Room.MAZE).maze(), read.room(Room.MAZE).maze());
	}

	@Test
	void infoShowsIt() throws DungeonException {
		setParts(winter);

		List<InfoLine> lines = winter.room(Room.MAZE).maze().describe();

		assertTrue(lines.contains(new InfoLine("  Exit", "east 8 (door 5159 66 5084 to 5159 69 5086)")), lines.toString());
	}
}
