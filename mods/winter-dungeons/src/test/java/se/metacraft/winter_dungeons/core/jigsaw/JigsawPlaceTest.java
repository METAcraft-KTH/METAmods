package se.metacraft.winter_dungeons.core.jigsaw;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Side;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** An admin stands in block 10 64 20 (its middle: 10.5, 20.5) with the wall behind them. */
class JigsawPlaceTest {
	private static final String OVERWORLD = "minecraft:overworld";

	private static Point standing(double x, double z, float yaw) {
		return new Point(OVERWORLD, x, 64.2, z, yaw, 12f);
	}

	private static JigsawPlace facing(float yaw, int size) {
		return JigsawPlace.at(standing(10.5, 20.5, yaw), size);
	}

	private static void assertPoint(double x, double y, double z, Point point) {
		assertEquals(x, point.x(), 1e-6);
		assertEquals(y, point.y(), 1e-6);
		assertEquals(z, point.z(), 1e-6);
	}

	@Test
	void itFacesWhereTheAdminLooksRoughly() {
		assertEquals(Side.SOUTH, facing(40, 4).facing());
		assertEquals(Side.WEST, facing(50, 4).facing());
		assertEquals(Side.NORTH, facing(-170, 4).facing());
		assertEquals(Side.EAST, facing(630, 4).facing());
	}

	@Test
	void aBoardOfFiveIsCentredOnTheBlock() {
		assertEquals(new BlockBox(OVERWORLD, 8, 64, 20, 12, 68, 20), facing(0, 5).box(5));
		assertEquals(new BlockBox(OVERWORLD, 8, 64, 20, 12, 68, 20), facing(180, 5).box(5));
		assertEquals(new BlockBox(OVERWORLD, 10, 64, 18, 10, 68, 22), facing(90, 5).box(5));
		assertEquals(new BlockBox(OVERWORLD, 10, 64, 18, 10, 68, 22), facing(-90, 5).box(5));
	}

	@Test
	void aBoardOfFourIsCentredOnTheNearestBlockEdge() {
		assertEquals(new BlockBox(OVERWORLD, 8, 64, 20, 11, 67, 20), JigsawPlace.at(standing(10.3, 20.5, 0), 4).box(4));
		assertEquals(new BlockBox(OVERWORLD, 9, 64, 20, 12, 67, 20), JigsawPlace.at(standing(10.7, 20.5, 0), 4).box(4));
		assertEquals(new BlockBox(OVERWORLD, 9, 64, 20, 12, 67, 20), JigsawPlace.at(standing(10.7, 20.5, 180), 4).box(4));
		assertEquals(new BlockBox(OVERWORLD, -13, 64, 20, -10, 67, 20), JigsawPlace.at(standing(-10.7, 20.5, 180), 4).box(4));
		assertEquals(new BlockBox(OVERWORLD, 10, 64, 19, 10, 67, 22), JigsawPlace.at(standing(10.5, 20.8, 90), 4).box(4));
	}

	@Test
	void tilesRunFromTheTopLeftAsSeenFromTheFront() {
		// Seen from the south, left is west.
		JigsawPlace south = JigsawPlace.at(standing(10.3, 20.5, 0), 4);
		assertPoint(8.5, 67.5, 20 + JigsawPlace.DEPTH, south.centre(4, 0));
		assertPoint(11.5, 67.5, 20 + JigsawPlace.DEPTH, south.centre(4, 3));
		assertPoint(8.5, 64.5, 20 + JigsawPlace.DEPTH, south.centre(4, 12));
		assertEquals(0f, south.centre(4, 0).yaw());
		// From the north, left is east; the wall is on the other side of the block.
		JigsawPlace north = JigsawPlace.at(standing(10.3, 20.5, 180), 4);
		assertPoint(11.5, 67.5, 21 - JigsawPlace.DEPTH, north.centre(4, 0));
		assertPoint(8.5, 67.5, 21 - JigsawPlace.DEPTH, north.centre(4, 3));
		assertEquals(180f, north.centre(4, 0).yaw());
		// From the west, left is north. From the east, left is south.
		assertPoint(11 - JigsawPlace.DEPTH, 68.5, 18.5, facing(90, 5).centre(5, 0));
		assertPoint(10 + JigsawPlace.DEPTH, 68.5, 22.5, facing(-90, 5).centre(5, 0));
		assertPoint(10 + JigsawPlace.DEPTH, 66.5, 20.5, facing(-90, 5).centre(5, 12));
	}

	@Test
	void lookingAtATileFindsIt() {
		for (float yaw : new float[] {0, 90, 180, -90}) {
			for (int size : new int[] {4, 5}) {
				JigsawPlace place = facing(yaw, size);
				for (int cell = 0; cell < size * size; cell++) {
					Point tile = place.centre(size, cell);
					Point eye = inFront(place, size, 3);

					Optional<JigsawPlace.Hit> hit = look(place, size, eye, tile, 6);

					assertEquals(cell, hit.orElseThrow().cell(), yaw + " " + size);
					assertEquals(Math.sqrt(Math.pow(eye.x() - tile.x(), 2) + Math.pow(eye.y() - tile.y(), 2)
							+ Math.pow(eye.z() - tile.z(), 2)), hit.get().distance(), 0.06);
				}
			}
		}
	}

	/** In front of the middle of the board. */
	private static Point inFront(JigsawPlace place, int size, double blocks) {
		Point first = place.centre(size, 0);
		Point last = place.centre(size, size * size - 1);
		return new Point(OVERWORLD, (first.x() + last.x()) / 2 + blocks * place.facing().dx(), (first.y() + last.y()) / 2,
				(first.z() + last.z()) / 2 + blocks * place.facing().dz(), 0f, 0f);
	}

	private static Optional<JigsawPlace.Hit> look(JigsawPlace place, int size, Point eye, Point at, double reach) {
		return place.hit(size, eye, at.x() - eye.x(), at.y() - eye.y(), at.z() - eye.z(), reach);
	}

	@Test
	void lookingPastItFromBehindOrFromTooFarFindsNothing() {
		JigsawPlace place = facing(0, 4);
		Point tile = place.centre(4, 5);
		Point beside = new Point(OVERWORLD, tile.x() - 4, tile.y(), tile.z(), 0f, 0f);

		assertTrue(look(place, 4, inFront(place, 4, 3), beside, 20).isEmpty());
		assertTrue(look(place, 4, inFront(place, 4, -3), tile, 20).isEmpty());
		assertTrue(look(place, 4, inFront(place, 4, 7), tile, 6).isEmpty());
		Point eye = inFront(place, 4, 3);
		assertTrue(place.hit(4, eye, eye.x() - tile.x(), eye.y() - tile.y(), eye.z() - tile.z(), 20).isEmpty());
		assertTrue(place.hit(4, eye, 1, 0, 0, 20).isEmpty());
		Point elsewhere = new Point("minecraft:the_nether", eye.x(), eye.y(), eye.z(), 0f, 0f);
		assertTrue(look(place, 4, elsewhere, tile, 20).isEmpty());
	}

	/** The castle's board on the floor by the ice wall: read from the south, its top row the northernmost. */
	private static final JigsawPlace LYING = new JigsawPlace(OVERWORLD, 23, 87, -68, Side.SOUTH, true);

	@Test
	void aLyingBoardCoversItsFloorAwayFromTheReader() {
		assertEquals(new BlockBox(OVERWORLD, 23, 87, -71, 26, 87, -68), LYING.box(4));
		assertPoint(23.5, 87 + JigsawPlace.DEPTH, -70.5, LYING.centre(4, 0));
		assertPoint(26.5, 87 + JigsawPlace.DEPTH, -70.5, LYING.centre(4, 3));
		assertPoint(23.5, 87 + JigsawPlace.DEPTH, -67.5, LYING.centre(4, 12));
		assertEquals(-90f, LYING.centre(4, 0).pitch());
		assertEquals(0f, new JigsawPlace(OVERWORLD, 0, 64, 0, Side.EAST).centre(4, 0).pitch());
		JigsawPlace west = new JigsawPlace(OVERWORLD, 0, 64, 0, Side.WEST, true);
		assertEquals(new BlockBox(OVERWORLD, 0, 64, 0, 3, 64, 3), west.box(4));
		assertPoint(3.5, 64 + JigsawPlace.DEPTH, 0.5, west.centre(4, 0));
	}

	@Test
	void lookingDownAtALyingTileFindsIt() {
		for (Side side : Side.values()) {
			JigsawPlace place = new JigsawPlace(OVERWORLD, 5, 64, 5, side, true);
			Point first = place.centre(4, 0);
			Point last = place.centre(4, 15);
			Point eye = new Point(OVERWORLD, (first.x() + last.x()) / 2 + 3 * side.dx(), 65.62,
					(first.z() + last.z()) / 2 + 3 * side.dz(), 0f, 0f);
			for (int cell = 0; cell < 16; cell++) {
				assertEquals(cell, look(place, 4, eye, place.centre(4, cell), 8).orElseThrow().cell(), side + " " + cell);
			}
			Point above = new Point(OVERWORLD, eye.x(), 63, eye.z(), 0f, 0f);
			assertTrue(look(place, 4, above, first, 8).isEmpty(), "from below");
			assertTrue(place.hit(4, eye, 0, 1, 0, 8).isEmpty(), "looking up");
		}
	}
}
