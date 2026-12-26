package se.metacraft.winter_dungeons.core.village;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.geometry.Turn;

import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The village of Room 1 (SPEC.md section 18). */
class VillagePlanTest {
	private static final VillagePlan.Area AREA = new VillagePlan.Area(-46, -74, 36, -4);
	/** Level from z -60 south; north of it (the slope) nothing may stand. */
	private static final VillagePlan.Terrain FIELD = (x, z) -> z >= -60 ? OptionalInt.of(76) : OptionalInt.empty();
	private static final Cell CART_START = new Cell(-3, 77, -12);
	private static final Cell SLOPE = new Cell(-1, 77, -48);

	private static VillagePlan.Village plan(long seed, VillagePlan.Terrain terrain) {
		return VillagePlan.plan(VillageDesign.bundled(), AREA, terrain, CART_START, SLOPE, List.of(CART_START, SLOPE), 2,
				new Random(seed));
	}

	@Test
	void theBundledPiecesAreThere() {
		VillageDesign design = VillageDesign.bundled();

		assertEquals(5, design.pieces(VillageDesign.Type.HOUSE).size());
		assertEquals(7, design.pieces(VillageDesign.Type.AMBIENCE).size());
		assertEquals(2, design.pieces(VillageDesign.Type.LIGHT).size());
		assertTrue(design.pieces(VillageDesign.Type.HOUSE).stream().allMatch(p -> p.front().isPresent()));
		assertEquals(1, design.ground());
	}

	@Test
	void theMainStreetLeadsFromTheCartToTheSlope() {
		VillagePlan.Village village = plan(1, FIELD);

		assertTrue(village.streets().contains(new VillagePlan.Column(CART_START.x(), CART_START.z())));
		assertTrue(village.streets().contains(new VillagePlan.Column(SLOPE.x(), SLOPE.z())));
		assertTrue(village.streets().stream().allMatch(c -> FIELD.ground(c.x(), c.z()).isPresent()));
	}

	@Test
	void sideStreetsEndAtStationsOnEitherSide() {
		for (long seed = 0; seed < 20; seed++) {
			VillagePlan.Village village = plan(seed, FIELD);
			// Two at the side streets' ends, then those on the streets between the houses.
			assertTrue(village.stations().size() >= 2 && village.stations().size() <= 2 + VillagePlan.EXTRA_STATIONS,
					"seed " + seed);
			for (Cell station : village.stations()) {
				assertTrue(village.streets().contains(new VillagePlan.Column(station.x(), station.z())));
				for (Cell other : village.stations()) {
					assertTrue(other == station || other.distanceTo(station) >= VillagePlan.SIDE_STREET_LEAST / 2.0,
							"seed " + seed + ": " + village.stations());
				}
			}
			Cell a = village.stations().get(0);
			Cell b = village.stations().get(1);
			assertEquals(77, a.y());
			assertTrue(village.streets().contains(new VillagePlan.Column(a.x(), a.z())));
			assertTrue(a.distanceTo(b) >= VillagePlan.SIDE_STREET_LEAST, "seed " + seed + ": " + a + " " + b);
			assertTrue(a.distanceTo(CART_START) >= VillagePlan.SIDE_STREET_LEAST / 2.0);
		}
	}

	@Test
	void housesFaceAStreetAndNothingStandsOnOne() {
		for (long n = 0; n < 20; n++) {
			final long seed = n;
			VillagePlan.Village village = plan(seed, FIELD);
			Set<VillagePlan.Column> streets = village.streets();
			long houses = village.pieces().stream().filter(p -> p.piece().type() == VillageDesign.Type.HOUSE).count();
			assertTrue(houses >= 3, "seed " + seed + ": only " + houses + " houses");
			for (VillagePlan.Placed piece : village.pieces()) {
				for (int x = piece.x(); x <= piece.maxX(); x++) {
					for (int z = piece.z(); z <= piece.maxZ(); z++) {
						assertFalse(streets.contains(new VillagePlan.Column(x, z)), "seed " + seed + ": " + piece);
					}
				}
				piece.frontMiddle().ifPresent(front -> {
					Side facing = piece.facing().orElseThrow();
					VillagePlan.Column step = new VillagePlan.Column(front.x() + facing.dx(), front.z() + facing.dz());
					assertTrue(streets.contains(step), "seed " + seed + ": no path in front of " + piece);
				});
			}
		}
	}

	@Test
	void piecesStandApartInTheAreaAndAwayFromTheStops() {
		for (long seed = 0; seed < 20; seed++) {
			VillagePlan.Village village = plan(seed, FIELD);
			List<Cell> stops = new java.util.ArrayList<>(List.of(CART_START, SLOPE));
			stops.addAll(village.stations());
			for (VillagePlan.Placed piece : village.pieces()) {
				assertTrue(piece.x() >= AREA.minX() + VillagePlan.EDGE && piece.maxX() <= AREA.maxX() - VillagePlan.EDGE);
				assertTrue(piece.z() >= -60 && piece.maxZ() <= AREA.maxZ() - VillagePlan.EDGE);
				for (Cell stop : stops) {
					assertTrue(piece.gapTo(stop.x(), stop.z(), stop.x(), stop.z()) >= VillagePlan.STOP_CLEARANCE);
				}
				for (VillagePlan.Placed other : village.pieces()) {
					if (other != piece) {
						assertTrue(piece.gapTo(other.x(), other.z(), other.maxX(), other.maxZ()) >= VillagePlan.GAP,
								piece + " and " + other);
					}
				}
			}
		}
	}

	@Test
	void theWellStandsAndLampsLineTheStreets() {
		VillagePlan.Village village = plan(3, FIELD);

		assertTrue(village.pieces().stream().anyMatch(p -> p.piece().name().equals("well")));
		assertTrue(village.pieces().stream().filter(p -> p.piece().type() == VillageDesign.Type.LIGHT).count() >= 4);
	}

	@Test
	void aVillageOfTheValleysSizeIsFullOfHouses() {
		// User, 2026-12-11: the village felt very empty. Houses line the streets, with footpaths to a second row.
		VillagePlan.Area valley = new VillagePlan.Area(-46, -74, 36, 34);
		VillagePlan.Terrain field = (x, z) -> z >= -45 ? OptionalInt.of(76) : OptionalInt.empty();
		Cell start = new Cell(-3, 77, 30);
		int houses = 0;
		for (long seed = 0; seed < 20; seed++) {
			VillagePlan.Village village = VillagePlan.plan(VillageDesign.bundled(), valley, field, start, SLOPE,
					List.of(start, SLOPE), 5, new Random(seed));
			houses += (int) village.pieces().stream().filter(p -> p.piece().type() == VillageDesign.Type.HOUSE).count();
			assertTrue(village.stations().size() >= 6, "seed " + seed + ": " + village.stations());
		}
		assertTrue(houses >= 20 * 8, houses + " houses in 20 villages");
	}

	@Test
	void everyRunGetsAnotherVillage() {
		Set<VillagePlan.Village> villages = new HashSet<>();
		for (long seed = 0; seed < 5; seed++) {
			villages.add(plan(seed, FIELD));
		}

		assertEquals(5, villages.size());
	}

	@Test
	void aTurnedPieceKeepsItsSizeAndTurnsItsFront() {
		VillageDesign.Piece house = VillageDesign.bundled().pieces(VillageDesign.Type.HOUSE).getFirst();
		VillagePlan.Placed turned = new VillagePlan.Placed(house, new Turn(1), 0, 0, 76);

		assertEquals(house.sizeZ(), turned.sizeX());
		assertEquals(house.sizeX(), turned.sizeZ());
		assertEquals(Side.WEST, turned.facing().orElseThrow()); // south turned a quarter clockwise
		assertEquals(0, turned.frontMiddle().orElseThrow().x());
	}
}
