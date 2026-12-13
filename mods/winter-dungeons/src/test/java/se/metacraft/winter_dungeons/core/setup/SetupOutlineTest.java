package se.metacraft.winter_dungeons.core.setup;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.Marker;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.room.Room;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SetupOutlineTest {
	private static final String OVERWORLD = "minecraft:overworld";

	private static BlockLocation block(int x, int y, int z) {
		return new BlockLocation(OVERWORLD, x, y, z);
	}

	private static List<OutlineDot> dotsAround(Dungeon dungeon, double x, double y, double z) {
		return SetupOutline.of(dungeon).dotsNear(OVERWORLD, x, y, z);
	}

	@Test
	void oneBlockQueueZoneIsOutlinedAtItsCornersAndEdgeMiddles() {
		Dungeon winter = new Dungeon("Winter");
		winter.setQueuePos1(block(10, 64, 10));
		winter.setQueuePos2(block(10, 64, 10));

		List<OutlineDot> dots = dotsAround(winter, 10, 64, 10);

		// 8 corners + one dot halfway along each of the 12 edges.
		assertEquals(20, dots.size());
		assertTrue(dots.stream().allMatch(d -> d.part() == OutlinePart.QUEUE_ZONE));
		assertTrue(dots.contains(new OutlineDot(OutlinePart.QUEUE_ZONE, 11, 65, 11)));
		assertTrue(dots.contains(new OutlineDot(OutlinePart.QUEUE_ZONE, 10.5, 64, 10)));
		assertTrue(dots.stream().allMatch(d -> d.x() >= 10 && d.x() <= 11 && d.y() >= 64 && d.y() <= 65));
	}

	private static Point at(double x, double y, double z) {
		return new Point(OVERWORLD, x, y, z, 0f, 0f);
	}

	private static Dungeon fullySetUp() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setQueuePos1(block(0, 64, 0));
		winter.setQueuePos2(block(4, 66, 4));
		winter.setTriggerPos1("hall", block(10, 64, 0));
		winter.setTriggerPos2("hall", block(14, 66, 4));
		winter.addSpawnPoint("hall", "minecraft:zombie", 2, at(12.5, 64, 2.5));
		winter.setBossPoint("hall", at(13.5, 64, 3.5));
		winter.setStart(at(8.5, 64, 2.5));
		winter.setExit(at(-3.5, 64, 2.5));
		winter.setRoomGatePos1(Room.RAILS, block(16, 64, 0));
		winter.setRoomGatePos2(Room.RAILS, block(16, 66, 2));
		winter.setRoomCheckpoint(Room.RAILS, at(15.5, 64, 0.5));
		winter.setRoomSlotPos1(Room.RAILS, block(16, 64, 4));
		winter.setRoomSlotPos2(Room.RAILS, block(18, 66, 6));
		winter.setVariantPos1(Room.RAILS, "caves", block(16, 64, 8));
		winter.setVariantPos2(Room.RAILS, "caves", block(18, 66, 10));
		winter.setVariantMarkers(Room.RAILS, "caves", m -> m.with(Marker.point("start", at(17.5, 64, 9.5))));
		winter.setBridgeSnowman(1, at(20.5, 64, 0.5));
		winter.setMazeCorner(block(26, 66, 0));
		return winter;
	}

	@Test
	void everyPartIsDrawnAndPointsAreColumnsAboveTheirPosition() throws DungeonException {
		List<OutlineDot> dots = dotsAround(fullySetUp(), 5, 65, 2);

		assertEquals(java.util.EnumSet.complementOf(java.util.EnumSet.of(OutlinePart.SELECTION)),
				java.util.EnumSet.copyOf(dots.stream().map(OutlineDot::part).toList()));
		List<OutlineDot> start = dots.stream().filter(d -> d.part() == OutlinePart.START).toList();
		assertTrue(start.stream().allMatch(d -> d.x() == 8.5 && d.z() == 2.5 && d.y() >= 64 && d.y() <= 66));
		assertTrue(start.contains(new OutlineDot(OutlinePart.START, 8.5, 64, 2.5)));
		assertTrue(start.contains(new OutlineDot(OutlinePart.START, 8.5, 66, 2.5)));
		assertTrue(dots.contains(new OutlineDot(OutlinePart.TRIGGER, 15, 67, 5)));
		assertTrue(dots.contains(new OutlineDot(OutlinePart.BOSS, 13.5, 64, 3.5)));
		assertTrue(dots.contains(new OutlineDot(OutlinePart.SPAWN_POINT, 12.5, 64, 2.5)));
		assertTrue(dots.contains(new OutlineDot(OutlinePart.EXIT, -3.5, 64, 2.5)));
	}

	@Test
	void onlyDotsNearTheViewerInTheirDimensionAreSent() {
		Dungeon winter = new Dungeon("Winter");
		winter.setQueuePos1(block(0, 64, 0));
		winter.setQueuePos2(block(199, 64, 0));
		winter.setStart(at(500, 64, 0));

		List<OutlineDot> dots = dotsAround(winter, 0, 64, 0);

		assertFalse(dots.isEmpty());
		assertTrue(dots.stream().allMatch(d -> d.part() == OutlinePart.QUEUE_ZONE && d.x() <= SetupOutline.RADIUS));
		assertEquals(List.of(), SetupOutline.of(winter).dotsNear("minecraft:the_nether", 0, 64, 0));
	}

	@Test
	void manyOverlappingBoxesAreCappedInTotal() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		for (int i = 0; i < 20; i++) {
			winter.setTriggerPos1("t" + i, block(0, 64, i));
			winter.setTriggerPos2("t" + i, block(30, 70, 30 + i));
		}

		List<OutlineDot> dots = dotsAround(winter, 15, 67, 15);

		assertEquals(SetupOutline.MAX_DOTS, dots.size());
	}

	@Test
	void namesTheTriggerTheViewerStandsIn() throws DungeonException {
		SetupOutline outline = SetupOutline.of(fullySetUp());

		assertEquals(java.util.Optional.of("hall"), outline.triggerAt(OVERWORLD, 14.9, 66.5, 0.2));
		assertEquals(java.util.Optional.empty(), outline.triggerAt(OVERWORLD, 15.1, 65, 2));
		assertEquals(java.util.Optional.empty(), outline.triggerAt("minecraft:the_nether", 12, 65, 2));
	}

	@Test
	void aHugeBoxGetsSparserDotsInsteadOfMoreOfThem() {
		Dungeon winter = new Dungeon("Winter");
		// 40 x 10 x 40 blocks: at half-block spacing that would be 720 dots.
		winter.setQueuePos1(block(0, 64, 0));
		winter.setQueuePos2(block(39, 73, 39));

		List<OutlineDot> dots = dotsAround(winter, 20, 68, 20);

		assertTrue(dots.size() <= 250, "got " + dots.size());
		assertTrue(dots.size() >= 200, "got " + dots.size());
		assertTrue(dots.contains(new OutlineDot(OutlinePart.QUEUE_ZONE, 40, 74, 40)));
	}

	@Test
	void queueZoneOutlineIsTheSameBoxWithoutTheOtherParts() throws DungeonException {
		Dungeon winter = fullySetUp();

		List<OutlineDot> zone = SetupOutline.queueZone(winter).dotsNear(OVERWORLD, 2, 65, 2);

		List<OutlineDot> fromShow = dotsAround(winter, 2, 65, 2).stream()
				.filter(d -> d.part() == OutlinePart.QUEUE_ZONE).toList();
		assertFalse(zone.isEmpty());
		assertEquals(fromShow, zone);
	}
}
