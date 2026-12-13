package se.metacraft.winter_dungeons.core.rails;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.function.Executable;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonEdit;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.DungeonStore;
import se.metacraft.winter_dungeons.core.dungeon.Dungeons;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.maze.MazeSetupTest;
import se.metacraft.winter_dungeons.core.room.PlacedVariant;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.VariantMarkers;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.InfoLine;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Room 1's own setup (SPEC.md section 18): the area built anew before each Run, and the cart's markers in it. */
public class RailsSetupTest {
	private static final String OVERWORLD = "minecraft:overworld";

	@TempDir
	Path dir;

	private final Dungeon winter = new Dungeon("Winter");

	private static BlockLocation block(int x, int y, int z) {
		return new BlockLocation(OVERWORLD, x, y, z);
	}

	private static Point at(double x, double y, double z) {
		return new Point(OVERWORLD, x, y, z, 90f, 10f);
	}

	private static String refusal(Executable action) {
		return assertThrows(DungeonException.class, action).getMessage();
	}

	/** What only Rails need: the area from (100, 64, 100) to (119, 73, 119) and every marker in it. */
	public static void setParts(Dungeon dungeon) throws DungeonException {
		dungeon.setRailsArea(block(100, 64, 100), block(119, 73, 119));
		dungeon.setRailsMarkers(RailsSetupTest::all);
	}

	private static VariantMarkers all(VariantMarkers markers) throws DungeonException {
		VariantMarkers m = RailsMarkers.cartStart(markers, block(101, 65, 101), Side.EAST);
		m = RailsMarkers.station(m, 1, block(109, 65, 101));
		m = RailsMarkers.station(m, 2, block(109, 65, 109));
		m = RailsMarkers.gateEnd(m, block(118, 65, 109));
		return RailsMarkers.entrance(m, at(101.5, 65, 105.5));
	}

	@BeforeEach
	void setUp() throws DungeonException {
		winter.setRoomGatePos1(Room.RAILS, block(0, 60, 0));
		winter.setRoomGatePos2(Room.RAILS, block(0, 62, 0));
		winter.setRoomCheckpoint(Room.RAILS, at(0, 64, 0));
	}

	private void mark(DungeonEdit<VariantMarkers> change) throws DungeonException {
		winter.setRailsMarkers(change);
	}

	private VariantMarkers markers() {
		return winter.room(Room.RAILS).rails().markers();
	}

	private List<String> missing() {
		return winter.room(Room.RAILS).missing(Room.RAILS);
	}

	@Test
	void aRailsRoomNeedsItsAreaAndItsMarkers() throws DungeonException {
		assertEquals(List.of("area", "cart start", "gate end", "entrance"), missing());

		setParts(winter);

		assertEquals(List.of(), missing());
		assertTrue(winter.room(Room.RAILS).rails().placed().isPresent());
	}

	@Test
	void theMarkersLieInTheArea() throws DungeonException {
		setParts(winter);
		winter.setRailsArea(block(100, 64, 100), block(110, 73, 119));

		assertEquals(List.of("gate end in the area"), missing());
		assertTrue(winter.room(Room.RAILS).rails().placed().isEmpty());
	}

	@Test
	void stationsAreOptionalNumberedAndMoveUp() throws DungeonException {
		setParts(winter);
		assertEquals("The next new station is 3", refusal(() -> mark(m -> RailsMarkers.station(m, 4, block(101, 65, 109)))));

		mark(m -> RailsMarkers.removeStation(m, 1));
		assertEquals(List.of(block(101, 65, 101), block(109, 65, 109), block(118, 65, 109)), RailsMarkers.stops(markers()));

		mark(m -> RailsMarkers.removeStation(m, 1));
		assertEquals(List.of(), missing());
		assertEquals("There is no station 1", refusal(() -> mark(m -> RailsMarkers.removeStation(m, 1))));
	}

	@Test
	void twoStopsCantShareAPlace() throws DungeonException {
		setParts(winter);
		mark(m -> RailsMarkers.station(m, 2, block(101, 65, 101)));

		assertEquals(List.of("station 2 in a place of its own"), missing());
	}

	@Test
	void settingAMarkerAgainMovesIt() throws DungeonException {
		setParts(winter);
		mark(m -> RailsMarkers.cartStart(m, block(102, 65, 102), Side.NORTH));
		mark(m -> RailsMarkers.station(m, 1, block(108, 65, 102)));

		assertEquals(List.of(block(102, 65, 102), block(108, 65, 102), block(109, 65, 109), block(118, 65, 109)),
				RailsMarkers.stops(markers()));
		assertEquals(Side.NORTH, RailsMarkers.facing(markers()));
	}

	@Test
	void theAreaAndMarkersAreSavedAndLoaded() throws DungeonException {
		setParts(winter);
		new DungeonStore(dir).save(winter);

		Dungeon back = new DungeonStore(dir).loadAll().dungeons().getFirst();
		PlacedVariant placed = back.room(Room.RAILS).rails().placed().orElseThrow();

		assertEquals(winter.room(Room.RAILS), back.room(Room.RAILS));
		assertEquals(new BlockBox(OVERWORLD, 100, 64, 100, 119, 73, 119), placed.slot());
		assertEquals(List.of(block(101, 65, 101), block(109, 65, 101), block(109, 65, 109), block(118, 65, 109)),
				RailsMarkers.stops(placed.markers()));
		assertEquals(Side.EAST, RailsMarkers.facing(placed.markers()));
		assertEquals(at(101.5, 65, 105.5), RailsMarkers.entrance(placed.markers()));
	}

	@Test
	void infoListsTheAreaAndTheMarkers() throws DungeonException {
		setParts(winter);

		List<InfoLine> lines = DungeonInfo.describe(winter);

		assertTrue(lines.contains(new InfoLine("  Area", "100 64 100 to 119 73 119")), lines.toString());
		assertTrue(lines.contains(new InfoLine("    Cart start", "101 65 101, facing east")), lines.toString());
		assertTrue(lines.contains(new InfoLine("    Station 2", "109 65 109")), lines.toString());
		assertTrue(lines.contains(new InfoLine("    Gate end", "118 65 109")), lines.toString());
		assertTrue(lines.contains(new InfoLine("    Entrance", "101 65 105")), lines.toString());
	}

	@Test
	void theAreaCantOverlapTheMaze() throws DungeonException {
		MazeSetupTest.setParts(winter);
		BlockBox grid = winter.mazeBox().orElseThrow();

		assertEquals("That overlaps the maze", refusal(() -> winter.setRailsArea(grid.lowest(), grid.lowest())));
	}

	@Test
	void theAreaCantOverlapAnotherDungeonsBuild() throws DungeonException {
		Dungeons dungeons = new Dungeons();
		Dungeon summer = dungeons.create("Summer");
		Dungeon autumn = dungeons.create("Autumn");
		dungeons.setRailsArea(summer, block(0, 64, 0), block(9, 70, 9));

		assertEquals("That overlaps Summer's Rails area",
				refusal(() -> dungeons.setRailsArea(autumn, block(5, 64, 5), block(15, 70, 15))));
		assertNull(autumn.room(Room.RAILS).rails().area());
	}

	@Test
	void theFacingIsWhereTheAdminLooks() {
		assertEquals(Side.SOUTH, Side.ofYaw(0));
		assertEquals(Side.WEST, Side.ofYaw(90));
		assertEquals(Side.NORTH, Side.ofYaw(-179));
		assertEquals(Side.EAST, Side.ofYaw(-91));
		assertEquals(Side.EAST, Side.ofYaw(269));
	}
}
