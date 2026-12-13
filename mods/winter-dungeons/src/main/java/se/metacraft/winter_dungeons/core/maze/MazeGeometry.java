package se.metacraft.winter_dungeons.core.maze;

import se.metacraft.winter_dungeons.core.boss.ArenaDesign;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.geometry.Turn;

import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Where the maze's grid, the globe, the tree and the door are in the world (SPEC.md section 16, Room 4).
 *
 * @param corner the grid's lowest corner: the outer seams' north-west corner at maze y 0, one below the floor's blocks
 */
public record MazeGeometry(MazeDesign design, BlockLocation corner) {
	/** Feet are 2 above maze y 0. */
	public static final int FEET = 2;

	/** The grid, seams round it included. */
	public BlockBox grid() {
		int size = design.gridSize();
		return new BlockBox(corner.dimension(), corner.x(), corner.y(), corner.z(), corner.x() + size - 1,
				corner.y() + design.height() - 1, corner.z() + size - 1);
	}

	/** A cell's lowest corner, where the piece in it begins. */
	public BlockLocation cellCorner(MazeLayout.At cell) {
		return new BlockLocation(corner.dimension(), corner.x() + 1 + design.pitch() * cell.x(), corner.y(),
				corner.z() + 1 + design.pitch() * cell.z());
	}

	/** The doorway in the outer seam on that side of the edge cell, at feet height. */
	public BlockLocation seam(MazeEdge edge) {
		MazeLayout.At cell = edge.cell(design.gridCells());
		BlockLocation c = cellCorner(cell);
		int middle = design.cell() / 2;
		int last = design.gridSize() - 1;
		int y = corner.y() + FEET;
		return switch (edge.side()) {
			case WEST -> new BlockLocation(corner.dimension(), corner.x(), y, c.z() + middle);
			case EAST -> new BlockLocation(corner.dimension(), corner.x() + last, y, c.z() + middle);
			case NORTH -> new BlockLocation(corner.dimension(), c.x() + middle, y, corner.z());
			case SOUTH -> new BlockLocation(corner.dimension(), c.x() + middle, y, corner.z() + last);
		};
	}

	/** Every cell at the edge, with the side that faces out. */
	public List<MazeEdge> edges() {
		return Stream.of(Side.values()).flatMap(side -> IntStream.range(0, design.gridCells())
				.mapToObj(i -> new MazeEdge(side, i))).toList();
	}

	/** The edge whose outer doorway is nearest. */
	public MazeEdge nearestEdge(BlockLocation to) {
		return edges().stream().min(Comparator.comparingDouble(edge -> distance(seam(edge), to))).orElseThrow();
	}

	static double distance(BlockLocation a, BlockLocation b) {
		return Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.y() - b.y(), 2) + Math.pow(a.z() - b.z(), 2));
	}

	// ---- the globe ----

	/**
	 * The globe as it stands outside that edge: turned so that one of its doors is just outside the edge's doorway.
	 *
	 * @param corner   its template's lowest corner once turned
	 * @param gridDoor the side (in the template) of the door that leads into the grid
	 */
	public record GlobePlace(BlockLocation corner, Turn turn, MazeDesign.Globe globe, Side gridDoor) {
		public BlockBox box() {
			return box(0, 0, 0, globe.sizeX() - 1, globe.sizeY() - 1, globe.sizeZ() - 1);
		}

		/** The door that doesn't lead into the grid: the way in (SPEC.md section 18), an open doorway. */
		public MazeDesign.GlobeDoor farDoor() {
			return globe.doors().stream().filter(door -> door.side() != gridDoor).findFirst().orElseThrow();
		}

		/** Where somebody stands in the far door's doorway, in the world. */
		public BlockLocation farDoorway() {
			MazeDesign.GlobeDoor door = farDoor();
			return new BlockLocation(corner.dimension(), corner.x() + turn.x(door.x(), door.z(), globe.sizeX(), globe.sizeZ()),
					corner.y() + door.y(), corner.z() + turn.z(door.x(), door.z(), globe.sizeX(), globe.sizeZ()));
		}

		/** Where the tree stands (the after tree's box). */
		public BlockBox tree() {
			return box(globe.treeX(), globe.treeY(), globe.treeZ(), globe.treeX() + globe.treeSizeX() - 1,
					globe.treeY() + globe.treeSizeY() - 1, globe.treeZ() + globe.treeSizeZ() - 1);
		}

		/** A box in the template's coordinates, in the world. */
		public BlockBox box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
			int sx = globe.sizeX();
			int sz = globe.sizeZ();
			int x1 = turn.x(minX, minZ, sx, sz);
			int z1 = turn.z(minX, minZ, sx, sz);
			int x2 = turn.x(maxX, maxZ, sx, sz);
			int z2 = turn.z(maxX, maxZ, sx, sz);
			return new BlockBox(corner.dimension(), corner.x() + Math.min(x1, x2), corner.y() + minY,
					corner.z() + Math.min(z1, z2), corner.x() + Math.max(x1, x2), corner.y() + maxY,
					corner.z() + Math.max(z1, z2));
		}
	}

	public GlobePlace globe(MazeEdge starter) {
		MazeDesign.Globe globe = design.globe();
		Side facing = starter.side().opposite();
		MazeDesign.GlobeDoor door = null;
		Turn turn = null;
		for (int quarters = 0; quarters < 4 && door == null; quarters++) {
			Turn t = new Turn(quarters);
			for (MazeDesign.GlobeDoor d : globe.doors()) {
				if (t.apply(d.side()) == facing) {
					door = d;
					turn = t;
					break;
				}
			}
		}
		if (door == null) {
			throw new IllegalStateException("the globe has no door");
		}
		BlockLocation seam = seam(starter);
		int doorX = seam.x() + starter.side().dx();
		int doorZ = seam.z() + starter.side().dz();
		int u = turn.x(door.x(), door.z(), globe.sizeX(), globe.sizeZ());
		int v = turn.z(door.x(), door.z(), globe.sizeX(), globe.sizeZ());
		return new GlobePlace(new BlockLocation(corner.dimension(), doorX - u, seam.y() - door.y(), doorZ - v), turn, globe,
				door.side());
	}

	// ---- the arena ----

	/**
	 * The Boss arena as it stands outside the exit (SPEC.md section 18): turned so that its porch leads out towards the
	 * maze, the porch's end just outside the exit's doorway.
	 *
	 * @param corner its template's lowest corner once turned
	 */
	public record ArenaPlace(BlockLocation corner, Turn turn, ArenaDesign arena) {
		public BlockBox box() {
			int sx = turn.sizeX(arena.sizeX(), arena.sizeZ());
			int sz = turn.sizeZ(arena.sizeX(), arena.sizeZ());
			return new BlockBox(corner.dimension(), corner.x(), corner.y(), corner.z(), corner.x() + sx - 1,
					corner.y() + arena.sizeY() - 1, corner.z() + sz - 1);
		}

		/** A position in the template, in the world. */
		public BlockLocation at(Cell local) {
			return new BlockLocation(corner.dimension(), corner.x() + turn.x(local.x(), local.z(), arena.sizeX(), arena.sizeZ()),
					corner.y() + local.y(), corner.z() + turn.z(local.x(), local.z(), arena.sizeX(), arena.sizeZ()));
		}

		/** Feet in the middle of its floor: where the Boss stands. */
		public BlockLocation middle() {
			return at(arena.middle());
		}

		/** Feet at the porch's end. */
		public BlockLocation porch() {
			return at(arena.porch());
		}

		/** The porch and its corridor, where the party gathers before the cut scene. */
		public BlockBox waiting() {
			BlockLocation a = at(arena.waitingMin());
			BlockLocation b = at(arena.waitingMax());
			return new BlockBox(corner.dimension(), Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z()),
					Math.max(a.x(), b.x()), Math.max(a.y(), b.y()), Math.max(a.z(), b.z()));
		}

		/** Where the party stands in the ring after the cut scene, looking towards the Boss. */
		public Point landing() {
			BlockLocation at = at(arena.landing());
			return new Point(corner.dimension(), at.x() + 0.5, at.y(), at.z() + 0.5, turn.apply(arena.landingFacing()).yaw(),
					0f);
		}

		/** The way the porch leads out, in the world. */
		public Side porchSide() {
			return turn.apply(arena.porchSide());
		}
	}

	public ArenaPlace arena(MazeEdge exit, ArenaDesign arena) {
		Turn turn = Turn.between(arena.porchSide(), exit.side().opposite());
		BlockLocation seam = seam(exit);
		int porchX = seam.x() + exit.side().dx();
		int porchZ = seam.z() + exit.side().dz();
		Cell porch = arena.porch();
		int u = turn.x(porch.x(), porch.z(), arena.sizeX(), arena.sizeZ());
		int v = turn.z(porch.x(), porch.z(), arena.sizeX(), arena.sizeZ());
		return new ArenaPlace(new BlockLocation(corner.dimension(), porchX - u, seam.y() - porch.y(), porchZ - v), turn, arena);
	}

	// ---- the exit ----

	/** How an exit piece is turned at that edge: its door faces out. */
	public Turn exitTurn(MazeDesign.Piece exit, MazeEdge edge) {
		return Turn.between(exit.door().orElseThrow().side(), edge.side());
	}

	/** The blocks of the exit's door, which open when the Room is cleared: those of all exit pieces, if they differ. */
	public BlockBox door(MazeEdge exit) {
		BlockBox all = null;
		BlockLocation at = cellCorner(exit.cell(design.gridCells()));
		for (MazeDesign.Piece piece : design.pieces(MazeDesign.Kind.EXIT)) {
			MazeDesign.LocalBox b = piece.door().orElseThrow().box();
			Turn turn = exitTurn(piece, exit);
			int sx = piece.sizeX(design.pitch());
			int sz = piece.sizeZ(design.pitch());
			int x1 = turn.x(b.minX(), b.minZ(), sx, sz);
			int z1 = turn.z(b.minX(), b.minZ(), sx, sz);
			int x2 = turn.x(b.maxX(), b.maxZ(), sx, sz);
			int z2 = turn.z(b.maxX(), b.maxZ(), sx, sz);
			BlockBox box = new BlockBox(at.dimension(), at.x() + Math.min(x1, x2), at.y() + b.minY(), at.z() + Math.min(z1, z2),
					at.x() + Math.max(x1, x2), at.y() + b.maxY(), at.z() + Math.max(z1, z2));
			all = all == null ? box : new BlockBox(at.dimension(), Math.min(all.minX(), box.minX()),
					Math.min(all.minY(), box.minY()), Math.min(all.minZ(), box.minZ()), Math.max(all.maxX(), box.maxX()),
					Math.max(all.maxY(), box.maxY()), Math.max(all.maxZ(), box.maxZ()));
		}
		return all;
	}
}
