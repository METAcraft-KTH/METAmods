package se.metacraft.winter_dungeons.core.presents;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.function.Executable;
import se.metacraft.winter_dungeons.core.bridge.BridgeConfig;
import se.metacraft.winter_dungeons.core.bridge.BridgeSetupTest;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.DungeonStore;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.maze.MazeConfig;
import se.metacraft.winter_dungeons.core.maze.MazeSetupTest;
import se.metacraft.winter_dungeons.core.rails.RailsConfig;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomParty;
import se.metacraft.winter_dungeons.core.room.RoomsConfig;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.InfoLine;
import se.metacraft.winter_dungeons.core.setup.OutlineDot;
import se.metacraft.winter_dungeons.core.setup.OutlinePart;
import se.metacraft.winter_dungeons.core.setup.SetupOutline;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.*;

class PresentSpotsSetupTest {
	private static final String OVERWORLD = "minecraft:overworld";

	@TempDir
	Path dir;

	private final Dungeon winter = new Dungeon("Winter");

	private static BlockLocation block(int x, int y, int z) {
		return new BlockLocation(OVERWORLD, x, y, z);
	}

	private static Point at(double x, double y, double z) {
		return new Point(OVERWORLD, x, y, z, 0f, 0f);
	}

	private static String refusal(Executable action) {
		return assertThrows(DungeonException.class, action).getMessage();
	}

	private List<Point> bridgeSpots() {
		return winter.room(Room.BRIDGE).bridge().presents();
	}

	@Test
	void theBridgesSpotsAreNumberedInOrder() throws DungeonException {
		assertEquals(1, winter.addBridgePresent(at(1.5, 64, 0.5)));
		assertEquals(2, winter.addBridgePresent(at(2.5, 64, 0.5)));
		assertEquals(3, winter.addBridgePresent(at(3.5, 64, 0.5)));
		assertEquals(List.of(Room.BRIDGE), winter.rooms());

		assertEquals(at(2.5, 64, 0.5), winter.removeBridgePresent(2));

		assertEquals(List.of(at(1.5, 64, 0.5), at(3.5, 64, 0.5)), bridgeSpots());
		assertEquals("There is no present spot 3", refusal(() -> winter.removeBridgePresent(3)));
		assertEquals("There is no present spot 0", refusal(() -> winter.removeBridgePresent(0)));
	}

	@Test
	void twoSpotsCantBeTheSame() throws DungeonException {
		winter.addBridgePresent(at(1.5, 64, 0.5));
		winter.addBridgePresent(at(2.5, 64, 0.5));
		assertEquals("Present spot 2 is there already", refusal(() -> winter.addBridgePresent(at(2.9, 64, 0.7))));
		winter.addBridgePresent(at(2.5, 67, 0.5));
		winter.addBridgePresent(new Point("minecraft:the_nether", 2.5, 64, 0.5, 0f, 0f));
	}

	@Test
	void aSpotIsNotInAJigsaw() throws DungeonException {
		winter.addJigsaw(at(0, 64, 0)); // blocks -2 to 1
		winter.setFinalJigsaw(at(10.5, 64, 0)); // blocks 8 to 12
		assertEquals("That is in jigsaw 1", refusal(() -> winter.addBridgePresent(at(1.5, 65, 0.5))));
		assertEquals("That is in the final jigsaw", refusal(() -> winter.addBridgePresent(at(8.5, 64, 0.5))));

		winter.addBridgePresent(at(2.5, 64, 0.5));
		winter.addBridgePresent(at(20.5, 64, 0.5));
		assertEquals("Present spot 2 is in there", refusal(() -> winter.addJigsaw(at(20, 64, 0))));
		assertEquals("Present spot 1 is in there", refusal(() -> winter.setFinalJigsaw(at(4.5, 64, 0))));
	}

	@Test
	void theyAreSavedAndLoaded() throws DungeonException {
		BridgeSetupTest.setParts(winter);
		winter.addBridgePresent(at(1.5, 64, 0.5));
		winter.addBridgePresent(at(2.5, 64, 0.5));
		winter.setBridgeFarPos1(block(51, 63, -5));
		new DungeonStore(dir).save(winter);

		DungeonStore.LoadResult loaded = new DungeonStore(dir).loadAll();

		assertEquals(List.of(), loaded.problems());
		assertEquals(winter.room(Room.BRIDGE), loaded.dungeons().getFirst().room(Room.BRIDGE));
		assertEquals(2, loaded.dungeons().getFirst().room(Room.BRIDGE).bridge().presents().size());
	}

	@Test
	void aFileFromBeforePresentsLoads() throws Exception {
		Files.writeString(dir.resolve("Winter.json"), "{\"formatVersion\": 1, \"name\": \"Winter\", \"rooms\": {\"bridge\":"
				+ " {\"bridge\": {\"snowmen\": {}, \"jigsaws\": []}}}}");

		DungeonStore.LoadResult loaded = new DungeonStore(dir).loadAll();

		assertEquals(List.of(), loaded.problems());
		assertEquals(List.of(), loaded.dungeons().getFirst().room(Room.BRIDGE).bridge().presents());
	}

	@Test
	void withATreeTheBridgeNeedsAsManyAsThereArePresents() throws DungeonException {
		BridgeSetupTest.setParts(winter);
		winter.addBridgePresent(at(1.5, 64, 0.5));
		MazeSetupTest.setParts(winter);

		assertEquals(List.of("Bridge present spots (1 of 4)"), winter.missingPresentSpots(4));
		assertTrue(winter.missingParts(RoomsConfig.defaults()).containsAll(winter.missingPresentSpots(4)));
		assertTrue(refusal(() -> winter.open(RoomsConfig.defaults())).contains("Bridge present spots (1 of 4)"));

		for (int x = 2; x <= 4; x++) {
			winter.addBridgePresent(at(x + 0.5, 64, 0.5));
		}
		assertEquals(List.of(), winter.missingPresentSpots(4));
		assertEquals(List.of("Bridge present spots (4 of 5)"), winter.missingPresentSpots(5));
		assertEquals(List.of(), winter.missingPresentSpots(0));
	}

	@Test
	void withoutAMazeThereIsNoTreeSoNoneAreNeeded() throws DungeonException {
		BridgeSetupTest.setParts(winter);

		assertEquals(List.of(), winter.missingPresentSpots(4));
	}

	@Test
	void theBiggestNumberOfAnyPartySizeCounts() {
		RoomParty row = RoomsConfig.defaults().party(1);
		RoomsConfig config = new RoomsConfig(List.of(row, new RoomParty(4, 1, 4, 1, 7), row), 4,
				RoomsConfig.defaults().jigsaws(), RailsConfig.defaults(), BridgeConfig.defaults(), MazeConfig.defaults(), 8);

		assertEquals(7, config.mostPresents());
	}

	@Test
	void infoListsThem() throws DungeonException {
		winter.addBridgePresent(at(1.5, 64, 0.5));
		winter.setMazeCorner(block(5000, 66, 5000));

		List<InfoLine> lines = DungeonInfo.describe(winter, OptionalLong.empty(), RoomsConfig.defaults());

		assertTrue(lines.contains(new InfoLine("  Present spot 1", "1 64 0")), lines.toString());
		assertTrue(lines.stream().anyMatch(l -> l.label().equals("Missing")
				&& l.value().contains("Bridge present spots (1 of 4)")), lines.toString());
	}

	@Test
	void showDrawsTheBridges() throws DungeonException {
		winter.addBridgePresent(at(1.5, 64, 0.5));

		assertTrue(SetupOutline.of(winter).dotsNear(OVERWORLD, 0, 64, 0)
				.contains(new OutlineDot(OutlinePart.BRIDGE, 1.5, 64, 0.5)));
	}
}
