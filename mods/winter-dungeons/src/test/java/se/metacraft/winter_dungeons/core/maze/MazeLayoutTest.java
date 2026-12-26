package se.metacraft.winter_dungeons.core.maze;

import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.geometry.Turn;
import se.metacraft.winter_dungeons.core.maze.MazeLayout.At;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mazes put together from the user's pieces (SPEC.md section 16, Room 4), with the design that comes with the mod. */
class MazeLayoutTest {
	private static final MazeDesign DESIGN = MazeDesign.bundled();
	private static final MazeGeometry GEOMETRY = new MazeGeometry(DESIGN, MazeSetupTest.block(1000, 64, 2000));
	private static final int N = DESIGN.gridCells();

	private static MazeLayout maze(MazeEdge starter, MazeEdge exit, long seed) throws DungeonException {
		return MazeLayout.generate(GEOMETRY, starter, exit, 0.08, seed);
	}

	/** Many mazes with the globe and the exit at random edges. */
	private static List<MazeLayout> many() throws DungeonException {
		Random random = new Random(7);
		List<MazeLayout> mazes = new java.util.ArrayList<>();
		while (mazes.size() < 60) {
			MazeEdge starter = new MazeEdge(Side.values()[random.nextInt(4)], random.nextInt(N));
			MazeEdge exit = new MazeEdge(Side.values()[random.nextInt(4)], random.nextInt(N));
			if (MazeLayout.problem(DESIGN, starter, exit).isEmpty()) {
				mazes.add(maze(starter, exit, random.nextLong()));
			}
		}
		return mazes;
	}

	@Test
	void theDesignHasEveryPieceTheUserBuilt() {
		for (MazeDesign.Section section : List.of(MazeDesign.Section.GINGERBREAD, MazeDesign.Section.SNOW)) {
			for (MazeDesign.Kind kind : List.of(MazeDesign.Kind.HALL, MazeDesign.Kind.CORNER, MazeDesign.Kind.T,
					MazeDesign.Kind.CROSS, MazeDesign.Kind.DEAD_END, MazeDesign.Kind.ROOM, MazeDesign.Kind.EXIT)) {
				assertEquals(kind == MazeDesign.Kind.HALL && section == MazeDesign.Section.SNOW ? 2 : 1,
						DESIGN.pieces(section, kind).size(), section + " " + kind);
			}
		}
		assertEquals(1, DESIGN.pieces(MazeDesign.Kind.CONNECTION).size());
		assertEquals(16, N);
		assertEquals(8, DESIGN.snowFrom());
	}

	@Test
	void everyCellHasOnePieceAndCanBeReached() throws DungeonException {
		for (MazeLayout maze : many()) {
			for (int x = 0; x < N; x++) {
				for (int z = 0; z < N; z++) {
					At at = new At(x, z);
					assertTrue(maze.pieceAt(at) != null && maze.pieceAt(at).covers(at));
					assertTrue(maze.walk(at) < Integer.MAX_VALUE, "can't reach " + at + "\n" + maze.picture());
				}
			}
		}
	}

	@Test
	void piecesLeadExactlyWhereTheMazeIsOpen() throws DungeonException {
		for (MazeLayout maze : many()) {
			for (MazeLayout.Placed placed : maze.pieces()) {
				Set<Map.Entry<At, Side>> openings = new HashSet<>(placed.openings());
				Set<Map.Entry<At, Side>> open = new HashSet<>();
				for (At at : maze.cells()) {
					if (maze.pieceAt(at) == placed) {
						for (Side side : maze.open(at)) {
							open.add(Map.entry(at, side));
						}
					}
				}
				assertEquals(open, openings, placed + "\n" + maze.picture());
				// And the next cell leads back.
				for (Map.Entry<At, Side> o : openings) {
					At next = o.getKey().next(o.getValue());
					if (next.x() >= 0 && next.z() >= 0 && next.x() < N && next.z() < N) {
						assertTrue(maze.open(next).contains(o.getValue().opposite()), placed + " -> " + next);
					}
				}
			}
		}
	}

	@Test
	void theSectionsOnlyMeetAtTheOneConnection() throws DungeonException {
		for (MazeLayout maze : many()) {
			List<MazeLayout.Placed> connections = maze.pieces().stream()
					.filter(p -> p.piece().kind() == MazeDesign.Kind.CONNECTION).toList();
			assertEquals(1, connections.size());
			MazeLayout.Placed connection = connections.getFirst();
			assertEquals(DESIGN.snowFrom() - 1, connection.cell().x());
			assertEquals(2, connection.cellsX());
			for (MazeLayout.Placed placed : maze.pieces()) {
				MazeDesign.Section section = placed.piece().section();
				if (section != MazeDesign.Section.BOTH) {
					assertEquals(DESIGN.section(placed.cell().x()), section, placed.toString());
				}
			}
			// Across the border only through the connection.
			for (int z = 0; z < N; z++) {
				At west = new At(DESIGN.snowFrom() - 1, z);
				if (maze.open(west).contains(Side.EAST)) {
					assertEquals(connection, maze.pieceAt(west));
				}
			}
		}
	}

	@Test
	void theGlobeJoinsAHallAndTheExitsDoorFacesOut() throws DungeonException {
		for (MazeLayout maze : many()) {
			MazeLayout.Placed hall = maze.pieceAt(maze.starter().cell(N));
			assertEquals(MazeDesign.Kind.HALL, hall.piece().kind());
			assertTrue(maze.open(maze.starter().cell(N)).contains(maze.starter().side()));
			MazeLayout.Placed exit = maze.exitPiece();
			assertEquals(MazeDesign.Kind.EXIT, exit.piece().kind());
			assertEquals(maze.exit().side(), exit.turn().apply(exit.piece().door().orElseThrow().side()));
			assertEquals(Set.of(maze.exit().side().opposite()), maze.open(maze.exit().cell(N)));
		}
	}

	@Test
	void bothExitsAndRoomsAndBothHallsTurnUp() throws DungeonException {
		Set<String> used = new HashSet<>();
		for (MazeLayout maze : many()) {
			maze.pieces().forEach(p -> used.add(p.piece().id()));
		}
		assertEquals(DESIGN.pieces().stream().map(MazeDesign.Piece::id).collect(java.util.stream.Collectors.toSet()), used);
	}

	@Test
	void theSameSeedGivesTheSameMaze() throws DungeonException {
		MazeEdge starter = new MazeEdge(Side.WEST, 8);
		MazeEdge exit = new MazeEdge(Side.EAST, 8);

		assertEquals(maze(starter, exit, 42).picture(), maze(starter, exit, 42).picture());
		assertNotEquals(maze(starter, exit, 42).picture(), maze(starter, exit, 43).picture());
	}

	@Test
	void globeAndExitNeedCellsThatDontLeadIntoEachOther() {
		assertThrows(DungeonException.class, () -> maze(new MazeEdge(Side.WEST, 0), new MazeEdge(Side.WEST, 0), 1));
		// West 0's hall leads east into north 1, the exit's cell.
		assertTrue(MazeLayout.problem(DESIGN, new MazeEdge(Side.WEST, 0), new MazeEdge(Side.NORTH, 1)).isPresent());
		assertTrue(MazeLayout.problem(DESIGN, new MazeEdge(Side.WEST, 0), new MazeEdge(Side.NORTH, 2)).isEmpty());
		// North 14 and east 1 leave nothing leading into the north-east corner cell.
		assertTrue(MazeLayout.problem(DESIGN, new MazeEdge(Side.NORTH, 14), new MazeEdge(Side.EAST, 1)).isPresent());
	}

	@Test
	void spotsAreInTheirCells() throws DungeonException {
		MazeLayout maze = maze(new MazeEdge(Side.SOUTH, 3), new MazeEdge(Side.NORTH, 12), 5);
		for (At at : maze.cells()) {
			Cell spot = maze.spot(at);
			BlockLocation corner = GEOMETRY.cellCorner(at);
			assertTrue(spot.x() >= corner.x() && spot.x() < corner.x() + DESIGN.cell()
					&& spot.z() >= corner.z() && spot.z() < corner.z() + DESIGN.cell(), at + " " + spot);
			assertTrue(spot.y() >= 64 + 2, at + " " + spot);
		}
	}

	@Test
	void ornamentsAndMobsHaveTheirPlaces() throws DungeonException {
		MazeLayout maze = maze(new MazeEdge(Side.WEST, 8), new MazeEdge(Side.EAST, 8), 9);
		List<At> ornaments = MazePlaces.ornaments(maze, 9, 0.8, 20, new Random(1));
		assertEquals(9, ornaments.size());
		assertEquals(9, new HashSet<>(ornaments).size());
		assertTrue(ornaments.stream().noneMatch(at -> at.equals(maze.starter().cell(N)) || at.equals(maze.exit().cell(N))));

		MazePlaces.MobType elf = new MazePlaces.MobType("dungeons:evil_elf", 1, new MazePlaces.MobSize(0.6, 1.95));
		List<MazePlaces.Mob> mobs = MazePlaces.mobs(maze, 16, 0, List.of(elf), 10, 16, new Random(1));
		assertEquals(16, mobs.size());
		assertTrue(mobs.stream().allMatch(m -> maze.walk(m.cell()) >= 16));
	}

	/** User, 2026-12-05: one in each room, never two in a room, the rest in dead ends. */
	@Test
	void ornamentsGoIntoEachRoomOnceThenIntoDeadEnds() throws DungeonException {
		for (MazeLayout maze : many()) {
			List<MazeLayout.Placed> rooms = maze.rooms();
			for (int count : List.of(1, 4, 6, 9)) {
				List<At> ornaments = MazePlaces.ornaments(maze, count, 0.5, 20, new Random(count));
				assertEquals(count, ornaments.size());
				Map<MazeLayout.Placed, Long> perRoom = new java.util.HashMap<>();
				ornaments.stream().map(maze::pieceAt).filter(rooms::contains).forEach(room -> perRoom.merge(room, 1L, Long::sum));
				assertTrue(perRoom.values().stream().allMatch(c -> c == 1), maze.picture());
				assertEquals(Math.min(count, rooms.size()), perRoom.size(), maze.picture());
				List<At> elsewhere = ornaments.stream().filter(at -> !rooms.contains(maze.pieceAt(at))).toList();
				if (elsewhere.size() <= maze.deadEnds().size()) {
					assertTrue(elsewhere.stream().allMatch(maze.deadEnds()::contains), maze.picture());
				}
			}
		}
	}

	@Test
	void roomsGetTheirOwnMobs() throws DungeonException {
		MazeLayout maze = maze(new MazeEdge(Side.WEST, 8), new MazeEdge(Side.EAST, 8), 9);
		MazePlaces.MobType elf = new MazePlaces.MobType("dungeons:evil_elf", 1, new MazePlaces.MobSize(0.6, 1.95));
		List<MazePlaces.Mob> mobs = MazePlaces.mobs(maze, 10, 3, List.of(elf), 10, 16, new Random(1));
		for (MazeLayout.Placed room : maze.rooms()) {
			assertEquals(3, mobs.stream().filter(m -> maze.pieceAt(m.cell()) == room).count(), maze.picture());
		}
		assertEquals(10 + 3 * maze.rooms().size(), mobs.size());
		assertEquals(mobs.size(), mobs.stream().map(MazePlaces.Mob::cell).distinct().count());
	}

	@Test
	void theSpreadOutPlacesGetPacksOfOneToThree() throws DungeonException {
		MazeLayout maze = maze(new MazeEdge(Side.WEST, 8), new MazeEdge(Side.EAST, 8), 9);
		MazePlaces.MobType elf = new MazePlaces.MobType("dungeons:evil_elf", 1, new MazePlaces.MobSize(0.6, 1.95));
		java.util.Set<Integer> sizes = new java.util.HashSet<>();
		for (long seed = 1; seed <= 10; seed++) {
			List<MazePlaces.Mob> mobs = MazePlaces.mobs(maze, 16, 0, List.of(elf), 10, 16, 3, new Random(seed));
			java.util.Map<At, Long> packs = mobs.stream()
					.collect(java.util.stream.Collectors.groupingBy(MazePlaces.Mob::cell, java.util.stream.Collectors.counting()));
			assertEquals(16, packs.size(), "16 places");
			packs.values().forEach(n -> {
				assertTrue(n >= 1 && n <= 3, "pack of " + n);
				sizes.add(n.intValue());
			});
			for (MazePlaces.Mob mob : mobs) {
				Cell spot = maze.spot(mob.cell());
				assertTrue(Math.abs(mob.at().x() - spot.x() - 0.5) <= 0.71 && Math.abs(mob.at().z() - spot.z() - 0.5) <= 0.71);
			}
			assertEquals(mobs.size(), mobs.stream().map(MazePlaces.Mob::at).distinct().count(), "not on top of each other");
		}
		assertEquals(java.util.Set.of(1, 2, 3), sizes);
	}

	@Test
	void eachBlockOfTheCellsBelongsToItsCell() throws DungeonException {
		MazeLayout maze = maze(new MazeEdge(Side.WEST, 8), new MazeEdge(Side.EAST, 8), 9);
		for (At at : List.of(new At(0, 0), new At(5, 7), new At(N - 1, N - 1))) {
			Cell spot = maze.spot(at);
			assertEquals(java.util.Optional.of(at), maze.cellAt(spot.x(), spot.z()));
		}
		assertTrue(maze.cellAt(GEOMETRY.corner().x(), GEOMETRY.corner().z()).isEmpty());
	}

	@Test
	void theGlobesDoorIsJustOutsideTheEdgesDoorwayOnEverySide() {
		for (Side side : Side.values()) {
			MazeEdge edge = new MazeEdge(side, 5);
			MazeGeometry.GlobePlace globe = GEOMETRY.globe(edge);
			BlockLocation seam = GEOMETRY.seam(edge);
			MazeDesign.GlobeDoor door = DESIGN.globe().doors().stream()
					.filter(d -> globe.turn().apply(d.side()) == side.opposite()).findFirst().orElseThrow();
			BlockBox at = globe.box(door.x(), door.y(), door.z(), door.x(), door.y(), door.z());
			assertEquals(MazeSetupTest.box(seam.x() + side.dx(), seam.y(), seam.z() + side.dz(), seam.x() + side.dx(),
					seam.y(), seam.z() + side.dz()), at, side.toString());
			assertTrue(!globe.box().intersects(GEOMETRY.grid()), side.toString());
			assertTrue(globe.box().contains(globe.tree()), side.toString());
		}
	}

	@Test
	void turnsGoBackAndForth() {
		for (int q = 0; q < 4; q++) {
			Turn turn = new Turn(q);
			for (int x = 0; x < 5; x++) {
				for (int z = 0; z < 3; z++) {
					int u = turn.x(x, z, 5, 3);
					int v = turn.z(x, z, 5, 3);
					assertTrue(u >= 0 && u < turn.sizeX(5, 3) && v >= 0 && v < turn.sizeZ(5, 3));
					assertEquals(x, turn.backX(u, v, 5, 3));
					assertEquals(z, turn.backZ(u, v, 5, 3));
				}
			}
		}
		assertEquals(Side.EAST, new Turn(1).apply(Side.NORTH));
		assertEquals(new Turn(3), Turn.between(Side.NORTH, Side.WEST));
	}
}
