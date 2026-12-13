package se.metacraft.winter_dungeons.core.room;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.function.Executable;
import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.DungeonStore;
import se.metacraft.winter_dungeons.core.dungeon.Marker;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.maze.MazeSetupTest;
import se.metacraft.winter_dungeons.core.run.Runs;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.InfoLine;
import se.metacraft.winter_dungeons.core.setup.OutlineDot;
import se.metacraft.winter_dungeons.core.setup.OutlinePart;
import se.metacraft.winter_dungeons.core.setup.SetupOutline;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class VariantSetupTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private static final String NETHER = "minecraft:the_nether";

	@TempDir
	Path dir;

	/** Maze (needing no Variants by itself) with everything, and a Slot of 10 x 5 x 20. */
	private final Dungeon winter = new Dungeon("Winter");

	private static BlockLocation block(int x, int y, int z) {
		return new BlockLocation(OVERWORLD, x, y, z);
	}

	private static Point at(double x, double y, double z) {
		return new Point(OVERWORLD, x, y, z, 90f, 10f);
	}

	@BeforeEach
	void setUp() throws DungeonException {
		MazeSetupTest.setParts(winter);
		winter.setRoomSlotPos1(Room.MAZE, block(109, 64, 119));
		winter.setRoomSlotPos2(Room.MAZE, block(100, 68, 100));
	}

	/** A box of the Slot's size, from (x, 70, 0). */
	private void build(String variant, int x) throws DungeonException {
		winter.setVariantPos1(Room.MAZE, variant, block(x, 70, 0));
		winter.setVariantPos2(Room.MAZE, variant, block(x + 9, 74, 19));
	}

	private static String refusal(Executable action) {
		return assertThrows(DungeonException.class, action).getMessage();
	}

	private List<String> usable() {
		return winter.room(Room.MAZE).usableVariants(Room.MAZE);
	}

	@Test
	void aRoomWithASlotNeedsASavedVariant() throws DungeonException {
		assertEquals(List.of("Variant"), winter.room(Room.MAZE).missing(Room.MAZE));

		build("caves", 200);
		assertEquals(List.of("Variant"), winter.room(Room.MAZE).missing(Room.MAZE));

		winter.saveVariant(Room.MAZE, "caves", 1);
		assertEquals(List.of(), winter.room(Room.MAZE).missing(Room.MAZE));
		assertEquals(List.of("caves"), usable());
	}

	@Test
	void aBuildInASlotCantBeSavedDuringARun() throws DungeonException {
		Runs runs = new Runs(() -> new java.util.UUID(0, 9));
		build("caves", 200);
		winter.setVariantPos1(Room.MAZE, "inside", block(100, 64, 100));
		winter.setVariantPos2(Room.MAZE, "inside", block(109, 68, 119));
		assertEquals(5, winter.checkVariantSave(Room.MAZE, "inside", runs).size().y());

		runs.start(winter, Difficulty.EASY, List.of(new java.util.UUID(0, 1)), DungeonsConfig.defaults(), 0, 0);
		assertEquals("Variant inside lies in the Maze Slot, and Winter has an active Run - wait for it to end",
				refusal(() -> winter.checkVariantSave(Room.MAZE, "inside", runs)));
		assertEquals(5, winter.checkVariantSave(Room.MAZE, "caves", runs).size().y());
	}

	@Test
	void aRoomWithAVariantNeedsASlot() throws DungeonException {
		Dungeon summer = new Dungeon("Summer");
		summer.setVariantPos1(Room.MAZE, "a", block(0, 0, 0));

		assertEquals(List.of("Gate", "checkpoint", "Slot"), summer.room(Room.MAZE).missing(Room.MAZE).subList(0, 3));
	}

	@Test
	void saveIsRefusedIfTheSizeDiffersFromTheSlot() throws DungeonException {
		build("caves", 200);
		winter.setVariantPos2(Room.MAZE, "caves", block(209, 75, 19));

		assertEquals("Variant caves is 10 × 6 × 20, but the Maze Slot is 10 × 5 × 20",
				refusal(() -> winter.saveVariant(Room.MAZE, "caves", 1)));
		assertEquals(List.of(), usable());
	}

	@Test
	void saveIsRefusedWithoutVariantCornersOrSlot() throws DungeonException {
		assertEquals("Winter has no Maze Variant named caves",
				refusal(() -> winter.saveVariant(Room.MAZE, "caves", 1)));

		winter.setVariantPos1(Room.MAZE, "caves", block(0, 0, 0));
		assertEquals("Variant caves needs pos1 and pos2 in the same dimension",
				refusal(() -> winter.saveVariant(Room.MAZE, "caves", 1)));
		winter.setVariantPos2(Room.MAZE, "caves", new BlockLocation(NETHER, 9, 4, 19));
		assertEquals("Variant caves needs pos1 and pos2 in the same dimension",
				refusal(() -> winter.saveVariant(Room.MAZE, "caves", 1)));

		winter.setVariantPos1(Room.BRIDGE, "a", block(0, 0, 0));
		winter.setVariantPos2(Room.BRIDGE, "a", block(1, 1, 1));
		assertEquals("Set the Bridge Slot's pos1 and pos2 first",
				refusal(() -> winter.saveVariant(Room.BRIDGE, "a", 1)));
	}

	@Test
	void movingABuildsBoxLeavesWhatWasSaved() throws DungeonException {
		build("caves", 200);
		winter.saveVariant(Room.MAZE, "caves", 1);

		winter.setVariantPos1(Room.MAZE, "caves", block(0, 0, 0));

		assertEquals(List.of("caves"), usable());
	}

	@Test
	void resizingTheSlotMakesVariantsUnusableUntilSavedAgainMovingItDoesnt() throws DungeonException {
		build("caves", 200);
		winter.saveVariant(Room.MAZE, "caves", 1);

		winter.setRoomSlotPos1(Room.MAZE, block(110, 64, 119));
		assertEquals(List.of(), usable());
		assertEquals(List.of("Variant"), winter.room(Room.MAZE).missing(Room.MAZE));

		winter.setRoomSlotPos2(Room.MAZE, block(101, 68, 100));
		assertEquals(List.of("caves"), usable());
	}

	@Test
	void aSlotCanBeMovedFarAwayOneCornerAtATime() throws DungeonException {
		build("caves", 200);
		winter.saveVariant(Room.MAZE, "caves", 1);
		winter.setRoomSlotPos1(Room.BRIDGE, block(500, 64, 500));
		winter.setRoomSlotPos2(Room.BRIDGE, block(505, 64, 505));

		winter.setRoomSlotPos1(Room.MAZE, block(9009, 64, 9019));
		assertEquals(List.of(), usable());
		winter.setRoomSlotPos2(Room.MAZE, block(9000, 68, 9000));

		assertEquals(List.of("caves"), usable());
	}

	@Test
	void aTooBigVariantCantBeSaved() throws DungeonException {
		winter.setRoomSlotPos1(Room.MAZE, block(0, 0, 0));
		winter.setRoomSlotPos2(Room.MAZE, block(99, 90, 109));
		winter.setVariantPos1(Room.MAZE, "a", block(0, 0, 0));
		winter.setVariantPos2(Room.MAZE, "a", block(99, 90, 109));

		assertEquals("Variant a has 1001000 blocks (at most 1000000)",
				refusal(() -> winter.saveVariant(Room.MAZE, "a", 1)));
	}

	@Test
	void slotsOfOneDungeonCantOverlap() throws DungeonException {
		winter.setRoomSlotPos1(Room.BRIDGE, block(109, 60, 119));
		assertEquals("That overlaps the Maze Slot",
				refusal(() -> winter.setRoomSlotPos2(Room.BRIDGE, block(120, 64, 130))));

		winter.setRoomSlotPos2(Room.BRIDGE, block(120, 63, 130));
		assertNotNull(winter.room(Room.BRIDGE).slot());
	}

	@Test
	void variantNamesIgnoreCaseAndMustBeValid() throws DungeonException {
		build("Caves", 200);
		winter.setVariantPos1(Room.MAZE, "caves", block(1, 1, 1));

		assertEquals(List.of("Caves"),
				winter.room(Room.MAZE).variants().stream().map(Variant::name).toList());
		assertEquals("Variant names may only use letters, digits, _ and - (max 32)",
				refusal(() -> winter.setVariantPos1(Room.MAZE, "a/b", block(0, 0, 0))));
	}

	@Test
	void removedVariantIsGone() throws DungeonException {
		build("caves", 200);
		winter.saveVariant(Room.MAZE, "caves", 1);

		winter.removeVariant(Room.MAZE, "CAVES");

		assertEquals(List.of(), usable());
		assertEquals("Winter has no Maze Variant named caves",
				refusal(() -> winter.removeVariant(Room.MAZE, "caves")));
	}

	@Test
	void theRoomIsGoneWithItsLastPart() throws DungeonException {
		winter.setVariantPos1(Room.BRIDGE, "a", block(0, 0, 0));

		winter.removeVariant(Room.BRIDGE, "a");

		assertFalse(winter.rooms().contains(Room.BRIDGE));
	}

	@Test
	void markersAreSavedRelativeToTheBuildAndPlacedInTheSlot() throws DungeonException {
		build("caves", 200);
		winter.setVariantMarkers(Room.MAZE, "caves", m -> m
				.with(Marker.point("start", at(201.5, 71, 2.5)))
				.with(Marker.box("station", block(203, 70, 3), block(204, 71, 4)))
				.with(Marker.block("station", block(209, 74, 19)))
				.with(Marker.point("mob", at(202, 70, 1)).with("type", "minecraft:zombie")));
		winter.saveVariant(Room.MAZE, "caves", 1);

		PlacedVariant placed = winter.room(Room.MAZE).placed(Room.MAZE, "caves").orElseThrow();

		assertEquals("caves", placed.name());
		assertEquals(new BlockBox(OVERWORLD, 100, 64, 100, 109, 68, 119), placed.slot());
		assertEquals(Optional.of(at(101.5, 65, 102.5)), placed.markers().first("start").map(Marker::point));
		assertEquals(List.of(new BlockBox(OVERWORLD, 103, 64, 103, 104, 65, 104),
						new BlockBox(OVERWORLD, 109, 68, 119, 109, 68, 119)),
				placed.markers().of("station").stream().map(Marker::box).toList());
		assertEquals(Map.of("type", "minecraft:zombie"), placed.markers().first("mob").orElseThrow().data());
		assertEquals(Optional.empty(), placed.markers().first("finish"));
	}

	@Test
	void markersCanBeReplacedAndRemovedInOrder() {
		VariantMarkers markers = VariantMarkers.NONE
				.with(Marker.block("station", block(1, 0, 0)))
				.with(Marker.block("gate", block(9, 0, 0)))
				.with(Marker.block("station", block(2, 0, 0)))
				.replaced("station", 1, Marker.block("station", block(3, 0, 0)));
		assertEquals(List.of(block(1, 0, 0), block(3, 0, 0)),
				markers.of("station").stream().map(Marker::pos1).toList());

		markers = markers.without("station", 0);
		assertEquals(List.of(block(3, 0, 0)), markers.of("station").stream().map(Marker::pos1).toList());
		assertEquals(1, markers.without("station").all().size());
	}

	@Test
	void saveIsRefusedWithAMarkerOutsideTheBuild() throws DungeonException {
		build("caves", 200);
		winter.setVariantMarkers(Room.MAZE, "caves", m -> m.with(Marker.point("start", at(199.9, 71, 2))));
		assertEquals("start lies outside Variant caves", refusal(() -> winter.saveVariant(Room.MAZE, "caves", 1)));

		winter.setVariantMarkers(Room.MAZE, "caves", m -> m.without("start")
				.with(Marker.box("finish", block(201, 70, 1), block(201, 75, 1))));
		assertEquals("finish lies outside Variant caves", refusal(() -> winter.saveVariant(Room.MAZE, "caves", 1)));
	}

	@Test
	void movedMarkersOnlyCountOnceSavedAgain() throws DungeonException {
		build("caves", 200);
		winter.setVariantMarkers(Room.MAZE, "caves", m -> m.with(Marker.point("start", at(201, 70, 1))));
		winter.saveVariant(Room.MAZE, "caves", 1);

		winter.setVariantMarkers(Room.MAZE, "caves",
				m -> m.replaced("start", 0, Marker.point("start", at(205, 70, 5))));

		assertEquals(101, winter.room(Room.MAZE).placed(Room.MAZE, "caves").orElseThrow().markers().first("start").orElseThrow()
				.point().x());
		assertTrue(winter.variant(Room.MAZE, "caves").orElseThrow().markersChanged());
		winter.saveVariant(Room.MAZE, "caves", 2);
		assertFalse(winter.variant(Room.MAZE, "caves").orElseThrow().markersChanged());
	}

	@Test
	void whatWasPreparedIsOutdatedWhenTheVariantIsSavedAgainOrTheSlotMoves() throws DungeonException {
		build("caves", 200);
		winter.saveVariant(Room.MAZE, "caves", 1);
		Optional<VariantChoice> prepared = winter.room(Room.MAZE).choice(Room.MAZE, "caves");
		assertTrue(prepared.isPresent());
		assertEquals(prepared, winter.room(Room.MAZE).choice(Room.MAZE, "CAVES"));

		winter.saveVariant(Room.MAZE, "caves", 2);
		assertNotEquals(prepared, winter.room(Room.MAZE).choice(Room.MAZE, "caves"));

		winter.saveVariant(Room.MAZE, "caves", 1);
		assertEquals(prepared, winter.room(Room.MAZE).choice(Room.MAZE, "caves"));
		winter.setRoomSlotPos1(Room.MAZE, block(119, 64, 119));
		winter.setRoomSlotPos2(Room.MAZE, block(110, 68, 100));
		assertNotEquals(prepared, winter.room(Room.MAZE).choice(Room.MAZE, "caves"));

		winter.removeVariant(Room.MAZE, "caves");
		assertEquals(Optional.empty(), winter.room(Room.MAZE).choice(Room.MAZE, "caves"));
	}

	@Test
	void variantsAreSavedAndLoaded() throws DungeonException {
		build("caves", 200);
		winter.setVariantMarkers(Room.MAZE, "caves", m -> m
				.with(Marker.point("start", at(201.5, 71, 2.5)).with("type", "zombie"))
				.with(Marker.box("finish", block(201, 70, 1), null)));
		winter.saveVariant(Room.MAZE, "caves", 42);
		winter.setVariantPos1(Room.MAZE, "draft", block(1, 2, 3));
		new DungeonStore(dir).save(winter);

		Dungeon back = new DungeonStore(dir).loadAll().dungeons().getFirst();

		assertEquals(winter.room(Room.MAZE), back.room(Room.MAZE));
		assertEquals(List.of("caves"), back.room(Room.MAZE).usableVariants(Room.MAZE));
	}

	@Test
	void roomsFromBeforeVariantsLoad() throws Exception {
		Files.writeString(dir.resolve("Winter.json"), "{\"name\": \"Winter\", \"rooms\": {\"bridge\": {\"gatePos1\": "
				+ "{\"x\": 1, \"y\": 2, \"z\": 3}, \"gatePos2\": {\"x\": 1, \"y\": 2, \"z\": 3}, "
				+ "\"checkpoint\": {\"x\": 1, \"y\": 2, \"z\": 3}}}}");

		DungeonStore.LoadResult loaded = new DungeonStore(dir).loadAll();

		assertEquals(List.of(), loaded.problems());
		RoomSettings bridge = loaded.dungeons().getFirst().room(Room.BRIDGE);
		assertFalse(bridge.missing(Room.BRIDGE).contains("Slot"));
		assertNull(bridge.slot());
		assertEquals(List.of(), bridge.variants());
	}

	@Test
	void templatesLieBesideTheDungeonsFileAndGoWithIt() throws Exception {
		DungeonStore store = new DungeonStore(dir);
		Path file = store.variantFile("Winter", Room.MAZE, "Caves");
		assertEquals(dir.resolve("Winter").resolve("maze").resolve("caves.nbt"), file);
		Files.createDirectories(file.getParent());
		Files.writeString(file, "x");
		Path parkour = store.variantFile("Winter", Room.BRIDGE, "a");
		Files.createDirectories(parkour.getParent());
		Files.writeString(parkour, "x");
		store.save(winter);
		assertEquals(1, store.loadAll().dungeons().size());

		store.deleteVariants("Winter", Room.MAZE);
		assertFalse(Files.exists(file));
		assertTrue(Files.exists(parkour));

		store.deleteVariant("Winter", Room.BRIDGE, "A");
		assertFalse(Files.exists(parkour));
		store.deleteVariant("Winter", Room.BRIDGE, "A");

		Files.writeString(parkour, "x");
		store.delete("Winter");
		assertFalse(Files.exists(dir.resolve("Winter")));
	}

	@Test
	void infoListsSlotAndVariants() throws DungeonException {
		build("caves", 200);
		winter.saveVariant(Room.MAZE, "caves", 1);
		build("ice", 300);
		winter.setVariantPos1(Room.MAZE, "new", block(1, 2, 3));

		List<InfoLine> lines = DungeonInfo.describe(winter);

		assertTrue(lines.contains(new InfoLine("  Slot", "109 64 119 to 100 68 100 (10 × 5 × 20)")), lines.toString());
		assertTrue(lines.contains(new InfoLine("  Variant caves", "saved (built at 200 70 0 to 209 74 19)")),
				lines.toString());
		assertTrue(lines.contains(new InfoLine("  Variant ice", "not saved (built at 300 70 0 to 309 74 19)")),
				lines.toString());
		assertTrue(lines.contains(new InfoLine("  Variant new", "not saved (built at pos1 1 2 3, pos2 not set)")),
				lines.toString());

		winter.setRoomSlotPos1(Room.MAZE, block(110, 64, 119));
		assertTrue(DungeonInfo.describe(winter).contains(new InfoLine("  Variant caves",
				"saved, but is 10 × 5 × 20 and the Slot isn't (built at 200 70 0 to 209 74 19)")));
		winter.setRoomSlotPos1(Room.MAZE, block(109, 64, 119));
		winter.setVariantMarkers(Room.MAZE, "caves", m -> m.with(Marker.point("start", at(201, 70, 1))));
		assertTrue(DungeonInfo.describe(winter).contains(new InfoLine("  Variant caves",
				"saved, but its markers changed: save it again (built at 200 70 0 to 209 74 19)")));
	}

	@Test
	void showDrawsSlotsBuildsAndMarkers() throws DungeonException {
		build("caves", 110);
		winter.setVariantMarkers(Room.MAZE, "caves", m -> m
				.with(Marker.point("start", at(111.5, 71, 2.5)))
				.with(Marker.block("lever", block(113, 72, 3))));

		List<OutlineDot> near = SetupOutline.of(winter).dotsNear(OVERWORLD, 110, 70, 2);
		assertTrue(near.contains(new OutlineDot(OutlinePart.VARIANT, 110, 70, 0)));
		assertTrue(near.contains(new OutlineDot(OutlinePart.MARKER, 111.5, 71, 2.5)));
		assertTrue(near.contains(new OutlineDot(OutlinePart.MARKER, 114, 73, 4)));
		assertTrue(SetupOutline.of(winter).dotsNear(OVERWORLD, 100, 64, 100)
				.contains(new OutlineDot(OutlinePart.SLOT, 100, 64, 100)));
	}
}
