package se.metacraft.winter_dungeons.core.bridge;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.DungeonStore;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomSettings;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.InfoLine;
import se.metacraft.winter_dungeons.core.setup.OutlineDot;
import se.metacraft.winter_dungeons.core.setup.OutlinePart;
import se.metacraft.winter_dungeons.core.setup.SetupOutline;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class BridgeSetupTest {
	private static final String OVERWORLD = "minecraft:overworld";

	@TempDir
	Path dir;

	private final Dungeon winter = new Dungeon("Winter");

	static BlockLocation block(int x, int y, int z) {
		return new BlockLocation(OVERWORLD, x, y, z);
	}

	static Point at(double x, double y, double z) {
		return new Point(OVERWORLD, x, y, z, 90f, 0f);
	}

	private static void setGate(Dungeon dungeon) throws DungeonException {
		dungeon.setRoomGatePos1(Room.BRIDGE, block(90, 64, 0));
		dungeon.setRoomGatePos2(Room.BRIDGE, block(90, 66, 2));
		dungeon.setRoomCheckpoint(Room.BRIDGE, at(-5.5, 64, 1.5));
	}

	/** What only the Bridge needs: the bridge runs along x from 0 to 49, at y 64. */
	public static void setParts(Dungeon dungeon) throws DungeonException {
		dungeon.setBridgeSnowman(1, at(60.5, 64, 0.5));
		dungeon.setBridgeSnowman(2, at(62.5, 66, 5.5));
		dungeon.setBridgeSnowman(3, at(60.5, 64, 10.5));
		dungeon.setBridgeFarPos1(block(50, 63, -5));
		dungeon.setBridgeFarPos2(block(70, 70, 15));
		dungeon.setBridgeBoundsPos1(block(0, 63, -10));
		dungeon.setBridgeBoundsPos2(block(49, 80, 20));
		dungeon.addJigsaw(at(60.5, 64, -20));
		dungeon.addJigsaw(at(60.5, 64, -30));
		dungeon.addJigsaw(at(60.5, 64, -40));
		dungeon.setFinalJigsaw(at(60.5, 64, -50.5));
	}

	private List<String> missing() {
		return winter.room(Room.BRIDGE).missing(Room.BRIDGE);
	}

	@Test
	void aBridgeNeedsItsSnowmenFarSideAndBounds() throws DungeonException {
		setGate(winter);
		assertEquals(List.of("snowman 1", "snowman 2", "snowman 3", "far side", "bounds",
				"jigsaw locations (0 of 3)", "final jigsaw"), missing());
		assertTrue(winter.missingParts().contains("Bridge snowman 2"));

		setParts(winter);
		assertEquals(List.of(), missing());
	}

	@Test
	void anyPartMakesTheDungeonHaveTheRoom() throws DungeonException {
		winter.setBridgeSnowman(2, at(60, 64, 0));
		winter.setBridgeFarPos1(block(50, 63, -5));

		assertEquals(List.of(Room.BRIDGE), winter.rooms());
		assertEquals(List.of("Gate", "checkpoint", "snowman 1", "snowman 3", "far side", "bounds",
				"jigsaw locations (0 of 3)", "final jigsaw"), missing());
	}

	@Test
	void otherRoomsDontNeedTheBridgesParts() throws DungeonException {
		setGate(winter);
		winter.setRoomCheckpoint(Room.MAZE, at(0, 64, 0));

		assertFalse(winter.room(Room.MAZE).missing(Room.MAZE).contains("snowman 1"));
	}

	@Test
	void thereAreExactlyThreeSnowmen() {
		for (int number : new int[] {0, 4}) {
			assertEquals("The Bridge has snowmen 1 to 3", assertThrows(DungeonException.class,
					() -> winter.setBridgeSnowman(number, at(0, 64, 0))).getMessage());
		}
		assertEquals(List.of(), winter.rooms());
	}

	@Test
	void itIsSavedAndLoadedAlsoPartly() throws DungeonException {
		setGate(winter);
		setParts(winter);
		Dungeon summer = new Dungeon("Summer");
		summer.setBridgeSnowman(3, at(1, 2, 3));
		summer.setBridgeBoundsPos2(block(4, 5, 6));
		new DungeonStore(dir).save(winter);
		new DungeonStore(dir).save(summer);

		List<Dungeon> back = new DungeonStore(dir).loadAll().dungeons();

		for (Dungeon dungeon : List.of(winter, summer)) {
			assertEquals(dungeon.room(Room.BRIDGE), back.stream().filter(d -> d.name().equals(dungeon.name())).findFirst()
					.orElseThrow().room(Room.BRIDGE));
		}
	}

	@Test
	void aFileFromBeforeTheBridgeLoads() throws Exception {
		Files.writeString(dir.resolve("Winter.json"), "{\"formatVersion\": 1, \"name\": \"Winter\", \"rooms\": {\"bridge\":"
				+ " {\"gatePos1\": {\"x\": 1, \"y\": 2, \"z\": 3}, \"gatePos2\": null, \"checkpoint\": null}}}");

		DungeonStore.LoadResult loaded = new DungeonStore(dir).loadAll();

		assertEquals(List.of(), loaded.problems());
		assertEquals(new RoomSettings(block(1, 2, 3), null, null), loaded.dungeons().getFirst().room(Room.BRIDGE));
	}

	@Test
	void infoListsTheParts() throws DungeonException {
		setGate(winter);
		setParts(winter);

		List<InfoLine> lines = DungeonInfo.describe(winter);

		assertTrue(lines.contains(new InfoLine("  Snowman 2", "62 66 5")), lines.toString());
		assertTrue(lines.contains(new InfoLine("  Far side", "50 63 -5 to 70 70 15")), lines.toString());
		assertTrue(lines.contains(new InfoLine("  Bounds", "0 63 -10 to 49 80 20")), lines.toString());
	}

	@Test
	void showDrawsTheParts() throws DungeonException {
		setParts(winter);

		List<OutlineDot> dots = SetupOutline.of(winter).dotsNear(OVERWORLD, 50, 64, 0);

		assertTrue(dots.contains(new OutlineDot(OutlinePart.BRIDGE, 62.5, 68, 5.5)));
		assertTrue(dots.contains(new OutlineDot(OutlinePart.BRIDGE, 71, 71, 16)));
		assertTrue(dots.contains(new OutlineDot(OutlinePart.BRIDGE, 50, 81, 21)));
	}
}
