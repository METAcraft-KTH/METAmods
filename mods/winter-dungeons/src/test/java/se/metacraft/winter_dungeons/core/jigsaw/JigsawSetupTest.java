package se.metacraft.winter_dungeons.core.jigsaw;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.function.Executable;
import se.metacraft.winter_dungeons.core.bridge.BridgeSettings;
import se.metacraft.winter_dungeons.core.bridge.BridgeSetupTest;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.DungeonStore;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.InfoLine;
import se.metacraft.winter_dungeons.core.setup.OutlineDot;
import se.metacraft.winter_dungeons.core.setup.OutlinePart;
import se.metacraft.winter_dungeons.core.setup.SetupOutline;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JigsawSetupTest {
	private static final String OVERWORLD = "minecraft:overworld";

	@TempDir
	Path dir;

	private final Dungeon winter = new Dungeon("Winter");

	/** Looking south, with the wall to the north. */
	private static Point at(double x, double y, double z) {
		return new Point(OVERWORLD, x, y, z, 0f, 0f);
	}

	private BridgeSettings bridge() {
		return winter.room(Room.BRIDGE).bridge();
	}

	private static String refused(Executable change) {
		return assertThrows(DungeonException.class, change).getMessage();
	}

	@Test
	void aBridgeNeedsThreeLocationsAndTheFinalJigsaw() throws DungeonException {
		BridgeSetupTest.setParts(winter);
		assertEquals(List.of(), bridge().missing());

		winter.removeJigsaw(2);
		assertEquals(List.of("jigsaw locations (2 of 3)"), bridge().missing());
		winter.addJigsaw(at(500, 64, 0));
		winter.addJigsaw(at(510, 64, 0));
		assertEquals(List.of(), bridge().missing());

		Dungeon summer = new Dungeon("Summer");
		summer.addJigsaw(at(0, 64, 0));
		assertEquals(List.of(Room.BRIDGE), summer.rooms());
		assertTrue(summer.missingParts().containsAll(List.of("Bridge jigsaw locations (1 of 3)", "Bridge final jigsaw")),
				summer.missingParts().toString());
	}

	@Test
	void locationsAreNumberedInOrder() throws DungeonException {
		assertEquals(1, winter.addJigsaw(at(0.5, 64, 0)));
		assertEquals(2, winter.addJigsaw(at(10.5, 64, 0)));
		assertEquals(3, winter.addJigsaw(at(20.5, 64, 0)));

		JigsawPlace removed = winter.removeJigsaw(2);

		assertEquals(JigsawPlace.at(at(10.5, 64, 0), 4), removed);
		assertEquals(List.of(JigsawPlace.at(at(0.5, 64, 0), 4), JigsawPlace.at(at(20.5, 64, 0), 4)), bridge().jigsaws());
		assertEquals("There is no jigsaw 3", refused(() -> winter.removeJigsaw(3)));
		assertEquals("There is no jigsaw 0", refused(() -> winter.removeJigsaw(0)));
	}

	@Test
	void jigsawsCantOverlap() throws DungeonException {
		winter.addJigsaw(at(0, 64, 0));
		assertEquals("That overlaps jigsaw 1", refused(() -> winter.addJigsaw(at(3, 64, 0))));
		assertEquals("That overlaps jigsaw 1", refused(() -> winter.setFinalJigsaw(at(0.5, 66, 0))));
		winter.addJigsaw(at(4, 64, 0));
		winter.setFinalJigsaw(at(10.5, 64, 0));
		assertEquals("That overlaps the final jigsaw", refused(() -> winter.addJigsaw(at(10, 64, 0))));

		winter.setFinalJigsaw(at(11.5, 64, 0));
		assertEquals(JigsawPlace.at(at(11.5, 64, 0), 5), bridge().finalJigsaw());
	}

	@Test
	void theyAreSavedAndLoaded() throws Exception {
		winter.addJigsaw(at(0, 64, 0));
		winter.addJigsaw(new Point(OVERWORLD, 5, 64, 9, 90f, 0f));
		winter.setFinalJigsaw(new Point(OVERWORLD, 5, 64, 30, 180f, 0f));
		new DungeonStore(dir).save(winter);

		DungeonStore.LoadResult loaded = new DungeonStore(dir).loadAll();

		assertEquals(List.of(), loaded.problems());
		assertEquals(winter.room(Room.BRIDGE), loaded.dungeons().getFirst().room(Room.BRIDGE));
	}

	@Test
	void aFileFromBeforeTheJigsawsLoads() throws Exception {
		Files.writeString(dir.resolve("Winter.json"), "{\"formatVersion\": 1, \"name\": \"Winter\", \"rooms\": {\"bridge\":"
				+ " {\"bridge\": {\"snowmen\": {}, \"farPos1\": {\"dimension\": \"minecraft:overworld\", \"x\": 1, \"y\": 2,"
				+ " \"z\": 3}}}}}");

		DungeonStore.LoadResult loaded = new DungeonStore(dir).loadAll();

		assertEquals(List.of(), loaded.problems());
		assertEquals(List.of(), loaded.dungeons().getFirst().room(Room.BRIDGE).bridge().jigsaws());
		assertNull(loaded.dungeons().getFirst().room(Room.BRIDGE).bridge().finalJigsaw());
	}

	@Test
	void infoListsThem() throws DungeonException {
		winter.setBridgeSnowman(1, at(0, 0, 0));
		List<InfoLine> none = DungeonInfo.describe(winter);
		assertTrue(none.contains(new InfoLine("  Jigsaws", "not set")), none.toString());
		assertTrue(none.contains(new InfoLine("  Final jigsaw", "not set")), none.toString());

		winter.addJigsaw(at(0, 64, 0));
		winter.addJigsaw(new Point(OVERWORLD, 5.5, 64, 10, 90f, 0f));
		winter.setFinalJigsaw(new Point(OVERWORLD, 5.5, 64, 30.5, 180f, 0f));
		List<InfoLine> lines = DungeonInfo.describe(winter);

		assertTrue(lines.contains(new InfoLine("  Jigsaw 1", "-2 64 0 to 1 67 0, facing south")), lines.toString());
		assertTrue(lines.contains(new InfoLine("  Jigsaw 2", "5 64 8 to 5 67 11, facing west")), lines.toString());
		assertTrue(lines.contains(new InfoLine("  Final jigsaw", "3 64 30 to 7 68 30, facing north")), lines.toString());
	}

	@Test
	void showDrawsThemWithWhereTheyFace() throws DungeonException {
		winter.addJigsaw(at(0, 64, 0));
		winter.setFinalJigsaw(new Point(OVERWORLD, 5.5, 64, 30.5, 180f, 0f));

		List<OutlineDot> dots = SetupOutline.of(winter).dotsNear(OVERWORLD, 0, 64, 10);

		assertTrue(dots.contains(new OutlineDot(OutlinePart.BRIDGE, 2, 68, 1)), "corner of the box");
		assertTrue(dots.contains(new OutlineDot(OutlinePart.BRIDGE, 3, 64, 31)), "corner of the final one's box");
		assertTrue(dots.stream().anyMatch(d -> d.x() == 0 && d.y() == 66 && d.z() > 1.5), "south of the board's middle");
		assertTrue(dots.stream().anyMatch(d -> d.x() == 5.5 && d.y() == 66.5 && d.z() < 29.5), "north of the final one's");
	}
}
