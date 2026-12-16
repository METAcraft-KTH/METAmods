package se.metacraft.winter_dungeons.core.maze;

import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.geometry.Turn;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Random;
import java.util.Set;

/**
 * One maze, put together from the user's pieces (SPEC.md section 16, Room 4): which piece lies in which cell of the
 * grid, turned how, and which cells lead into each other. The gingerbread and snow sections only meet at the
 * connection; the globe joins a hall at the starter edge, the exit lies at the exit edge with its door facing out.
 * Every cell can be reached.
 */
public final class MazeLayout {
	/** Rooms per section, where they fit. */
	static final int ROOMS = 2;
	private static final int ATTEMPTS = 50;
	private static final int ROOM_TRIES = 200;

	/** A cell: column (west to east) and row (north to south) of the grid. */
	public record At(int x, int z) {
		public At next(Side side) {
			return new At(x + side.dx(), z + side.dz());
		}
	}

	/**
	 * A piece as it lies in the maze.
	 *
	 * @param cell its lowest cell once turned
	 */
	public record Placed(MazeDesign.Piece piece, At cell, Turn turn) {
		public int cellsX() {
			return turn.sizeX(piece.cellsX(), piece.cellsZ());
		}

		public int cellsZ() {
			return turn.sizeZ(piece.cellsX(), piece.cellsZ());
		}

		public boolean covers(At at) {
			return at.x() >= cell.x() && at.x() < cell.x() + cellsX() && at.z() >= cell.z() && at.z() < cell.z() + cellsZ();
		}

		/** Its ways out, once turned: the cell of the maze and the side. */
		List<Map.Entry<At, Side>> openings() {
			return piece.openings().stream().map(o -> Map.entry(new At(cell.x()
							+ turn.x(o.cellX(), o.cellZ(), piece.cellsX(), piece.cellsZ()), cell.z()
							+ turn.z(o.cellX(), o.cellZ(), piece.cellsX(), piece.cellsZ())), turn.apply(o.side()))).toList();
		}
	}

	private final MazeGeometry geometry;
	private final MazeEdge starter;
	private final MazeEdge exit;
	private final List<Placed> pieces;
	/** Which piece covers each cell. */
	private final Map<At, Placed> byCell;
	/** The sides of each cell that lead to the next cell (or out, for the globe's and exit's edges). */
	private final Map<At, Set<Side>> open;
	/** In blocks, from the starter cell. */
	private final Map<At, Integer> walks;

	private MazeLayout(MazeGeometry geometry, MazeEdge starter, MazeEdge exit, List<Placed> pieces, Map<At, Set<Side>> open) {
		this.geometry = geometry;
		this.starter = starter;
		this.exit = exit;
		this.pieces = List.copyOf(pieces);
		this.byCell = new HashMap<>();
		for (Placed placed : pieces) {
			for (int x = 0; x < placed.cellsX(); x++) {
				for (int z = 0; z < placed.cellsZ(); z++) {
					byCell.put(new At(placed.cell().x() + x, placed.cell().z() + z), placed);
				}
			}
		}
		this.open = open;
		this.walks = walks();
	}

	/**
	 * @param loops share of the walls between cells of a section that are opened besides those a maze needs
	 * @throws DungeonException if starter and exit are the same cell
	 */
	public static MazeLayout generate(MazeGeometry geometry, MazeEdge starter, MazeEdge exit, double loops, long seed)
			throws DungeonException {
		MazeDesign design = geometry.design();
		int n = design.gridCells();
		At s = starter.cell(n);
		At e = exit.cell(n);
		Optional<String> problem = problem(design, starter, exit);
		if (problem.isPresent()) {
			throw new DungeonException(problem.get());
		}
		Random random = new Random(seed);
		for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
			// Without rooms if they keep cutting cells off.
			Optional<MazeLayout> layout = new Builder(geometry, starter, exit, loops, random,
					attempt < ATTEMPTS / 2 ? ROOMS : 0).build();
			if (layout.isPresent()) {
				return layout.get();
			}
		}
		throw new DungeonException("No maze fits with the globe at " + starter.text() + " and the exit at " + exit.text());
	}

	/** Why the globe and the exit can't be at those edges: the cells they lead into must be plain cells. */
	public static Optional<String> problem(MazeDesign design, MazeEdge starter, MazeEdge exit) {
		int n = design.gridCells();
		At s = starter.cell(n);
		At e = exit.cell(n);
		if (s.equals(e)) {
			return Optional.of("The globe and the exit need different cells at the maze's edge");
		}
		if (s.next(starter.side().opposite()).equals(e) || e.next(exit.side().opposite()).equals(s)) {
			return Optional.of("The globe and the exit are too close: one leads straight into the other");
		}
		// A corner cell between the two would be cut off.
		for (At corner : List.of(new At(0, 0), new At(n - 1, 0), new At(0, n - 1), new At(n - 1, n - 1))) {
			Set<At> around = Set.of(new At(corner.x() == 0 ? 1 : n - 2, corner.z()), new At(corner.x(), corner.z() == 0 ? 1 : n - 2));
			if (!corner.equals(s) && !corner.equals(e) && around.equals(Set.of(s, e))) {
				return Optional.of("The globe and the exit are too close: they would cut off the corner cell between them");
			}
		}
		return Optional.empty();
	}

	/** Puts one maze together; empty if a part couldn't be reached. */
	private static final class Builder {
		private final MazeGeometry geometry;
		private final MazeDesign design;
		private final MazeEdge starter;
		private final MazeEdge exit;
		private final double loops;
		private final Random random;
		private final int rooms;
		private final int n;
		private final Map<At, Placed> taken = new HashMap<>();
		/** Cells that must stay plain cells, because something fixed leads into them. */
		private final Set<At> plain = new java.util.HashSet<>();
		private final Map<At, Set<Side>> open = new LinkedHashMap<>();
		private final Map<At, At> parent = new HashMap<>();
		private final List<Placed> placed = new ArrayList<>();

		Builder(MazeGeometry geometry, MazeEdge starter, MazeEdge exit, double loops, Random random, int rooms) {
			this.geometry = geometry;
			this.design = geometry.design();
			this.starter = starter;
			this.exit = exit;
			this.loops = loops;
			this.random = random;
			this.rooms = rooms;
			this.n = design.gridCells();
		}

		Optional<MazeLayout> build() {
			for (int x = 0; x < n; x++) {
				for (int z = 0; z < n; z++) {
					At at = new At(x, z);
					open.put(at, EnumSet.noneOf(Side.class));
					parent.put(at, at);
				}
			}
			At s = starter.cell(n);
			At e = exit.cell(n);
			// The globe's hall: out to the globe and straight in.
			MazeDesign.Piece hall = pick(design.pieces(design.section(s.x()), MazeDesign.Kind.HALL));
			Side in = starter.side().opposite();
			place(new Placed(hall, s, Turn.between(hall.openings().getFirst().side(), in)));
			open.get(s).add(starter.side());
			join(s, in);
			plain.add(s.next(in));
			// The exit of the section it is in; its door faces out.
			MazeDesign.Piece exitPiece = pick(design.pieces(design.section(e.x()), MazeDesign.Kind.EXIT));
			place(new Placed(exitPiece, e, geometry.exitTurn(exitPiece, exit)));
			join(e, exit.side().opposite());
			plain.add(e.next(exit.side().opposite()));
			if (!placeConnection()) {
				return Optional.empty();
			}
			for (MazeDesign.Section section : List.of(MazeDesign.Section.GINGERBREAD, MazeDesign.Section.SNOW)) {
				for (int room = 0; room < rooms; room++) {
					placeRoom(section);
				}
			}
			connectTheRest();
			if (!isConnected()) {
				return Optional.empty();
			}
			placePlainCells();
			return Optional.of(new MazeLayout(geometry, starter, exit, placed, open));
		}

		private MazeDesign.Piece pick(List<MazeDesign.Piece> from) {
			if (from.isEmpty()) {
				throw new IllegalStateException("the maze's design lacks a piece");
			}
			return from.get(random.nextInt(from.size()));
		}

		private void place(Placed piece) {
			placed.add(piece);
			for (int x = 0; x < piece.cellsX(); x++) {
				for (int z = 0; z < piece.cellsZ(); z++) {
					At at = new At(piece.cell().x() + x, piece.cell().z() + z);
					taken.put(at, piece);
					// Cells of one piece lead into each other.
					if (x > 0) {
						union(at, at.next(Side.WEST));
					}
					if (z > 0) {
						union(at, at.next(Side.NORTH));
					}
				}
			}
		}

		/** Opens the wall between the cell and the next one. */
		private void join(At at, Side side) {
			At next = at.next(side);
			open.get(at).add(side);
			open.get(next).add(side.opposite());
			union(at, next);
		}

		private boolean isFree(At at) {
			return isInside(at) && !taken.containsKey(at);
		}

		private boolean isInside(At at) {
			return at.x() >= 0 && at.z() >= 0 && at.x() < n && at.z() < n;
		}

		/** Across the sections' border, in a row where nothing fixed is in the way. */
		private boolean placeConnection() {
			MazeDesign.Piece piece = pick(design.pieces(MazeDesign.Kind.CONNECTION));
			// Its gingerbread end faces west.
			Turn turn = Turn.between(Side.NORTH, Side.WEST);
			List<Integer> rows = new ArrayList<>();
			for (int z = 0; z < n; z++) {
				At west = new At(design.snowFrom() - 1, z);
				At east = new At(design.snowFrom(), z);
				if (isFree(west) && isFree(east) && !plain.contains(west) && !plain.contains(east)
						&& isPlainable(west.next(Side.WEST)) && isPlainable(east.next(Side.EAST))) {
					rows.add(z);
				}
			}
			if (rows.isEmpty()) {
				return false;
			}
			int z = rows.get(random.nextInt(rows.size()));
			At west = new At(design.snowFrom() - 1, z);
			place(new Placed(piece, west, turn));
			for (Map.Entry<At, Side> opening : taken.get(west).openings()) {
				join(opening.getKey(), opening.getValue());
				plain.add(opening.getKey().next(opening.getValue()));
			}
			return true;
		}

		/** Inside the grid and free, or already meant to be a plain cell. */
		private boolean isPlainable(At at) {
			return isFree(at) || plain.contains(at) && !taken.containsKey(at);
		}

		/** Somewhere in the section, if its ways out lead into plain cells of that section. */
		private void placeRoom(MazeDesign.Section section) {
			List<MazeDesign.Piece> kinds = design.pieces(section, MazeDesign.Kind.ROOM);
			if (kinds.isEmpty()) {
				return;
			}
			for (int attempt = 0; attempt < ROOM_TRIES; attempt++) {
				MazeDesign.Piece piece = pick(kinds);
				Turn turn = new Turn(random.nextInt(4));
				Placed room = new Placed(piece, new At(random.nextInt(n), random.nextInt(n)), turn);
				if (fits(room, section)) {
					place(room);
					for (Map.Entry<At, Side> opening : room.openings()) {
						join(opening.getKey(), opening.getValue());
						plain.add(opening.getKey().next(opening.getValue()));
					}
					return;
				}
			}
		}

		private boolean fits(Placed room, MazeDesign.Section section) {
			for (int x = 0; x < room.cellsX(); x++) {
				for (int z = 0; z < room.cellsZ(); z++) {
					At at = new At(room.cell().x() + x, room.cell().z() + z);
					if (!isFree(at) || plain.contains(at) || design.section(at.x()) != section) {
						return false;
					}
				}
			}
			for (Map.Entry<At, Side> opening : room.openings()) {
				At next = opening.getKey().next(opening.getValue());
				if (!isPlainable(next) || design.section(next.x()) != section) {
					return false;
				}
			}
			return true;
		}

		/** A random spanning tree over the plain cells of each section, then some loops. */
		private void connectTheRest() {
			record Wall(At at, Side side) {
			}
			List<Wall> walls = new ArrayList<>();
			for (At at : open.keySet()) {
				for (Side side : List.of(Side.EAST, Side.SOUTH)) {
					At next = at.next(side);
					if (isInside(next) && !taken.containsKey(at) && !taken.containsKey(next)
							&& design.section(at.x()) == design.section(next.x())) {
						walls.add(new Wall(at, side));
					}
				}
			}
			Collections.shuffle(walls, random);
			List<Wall> left = new ArrayList<>();
			for (Wall wall : walls) {
				if (find(wall.at()) != find(wall.at().next(wall.side()))) {
					join(wall.at(), wall.side());
				} else {
					left.add(wall);
				}
			}
			for (Wall wall : left) {
				if (random.nextDouble() < loops) {
					join(wall.at(), wall.side());
				}
			}
		}

		private boolean isConnected() {
			At root = find(new At(0, 0));
			return open.keySet().stream().allMatch(at -> find(at).equals(root));
		}

		/** The piece whose ways out are the cell's open sides. */
		private void placePlainCells() {
			for (Map.Entry<At, Set<Side>> cell : open.entrySet()) {
				if (taken.containsKey(cell.getKey())) {
					continue;
				}
				Set<Side> sides = cell.getValue();
				List<Placed> fitting = new ArrayList<>();
				for (MazeDesign.Piece piece : design.pieces()) {
					if (piece.section() != design.section(cell.getKey().x()) || piece.cellsX() != 1 || piece.cellsZ() != 1
							|| piece.kind() == MazeDesign.Kind.EXIT || piece.openings().size() != sides.size()) {
						continue;
					}
					for (int quarters = 0; quarters < 4; quarters++) {
						Turn turn = new Turn(quarters);
						Set<Side> turned = EnumSet.noneOf(Side.class);
						piece.openings().forEach(o -> turned.add(turn.apply(o.side())));
						if (turned.equals(sides)) {
							fitting.add(new Placed(piece, cell.getKey(), turn));
						}
					}
				}
				if (fitting.isEmpty()) {
					throw new IllegalStateException("no piece leads " + sides + " in " + design.section(cell.getKey().x()));
				}
				place(fitting.get(random.nextInt(fitting.size())));
			}
		}

		private At find(At at) {
			At root = at;
			while (!parent.get(root).equals(root)) {
				root = parent.get(root);
			}
			while (!parent.get(at).equals(root)) {
				At next = parent.get(at);
				parent.put(at, root);
				at = next;
			}
			return root;
		}

		private void union(At a, At b) {
			parent.put(find(a), find(b));
		}
	}

	// ---- what it is ----

	public MazeGeometry geometry() {
		return geometry;
	}

	public MazeEdge starter() {
		return starter;
	}

	public MazeEdge exit() {
		return exit;
	}

	public List<Placed> pieces() {
		return pieces;
	}

	public Placed pieceAt(At cell) {
		return byCell.get(cell);
	}

	/** The exit piece chosen for this maze. */
	public Placed exitPiece() {
		return byCell.get(exit.cell(geometry.design().gridCells()));
	}

	public Set<At> cells() {
		return Collections.unmodifiableSet(open.keySet());
	}

	/** The sides of the cell that lead on: into the next cell, or out at the starter and exit edges. */
	public Set<Side> open(At cell) {
		return Collections.unmodifiableSet(open.get(cell));
	}

	/** Cells one way leads into; those of a room or the connection all lead into each other. */
	private List<At> next(At cell) {
		List<At> next = new ArrayList<>();
		int n = geometry.design().gridCells();
		for (Side side : Side.values()) {
			At other = cell.next(side);
			if (other.x() < 0 || other.z() < 0 || other.x() >= n || other.z() >= n) {
				continue;
			}
			if (open.get(cell).contains(side) || byCell.get(cell) == byCell.get(other)) {
				next.add(other);
			}
		}
		return next;
	}

	private Map<At, Integer> walks() {
		Map<At, Integer> walks = new HashMap<>();
		At start = starter.cell(geometry.design().gridCells());
		walks.put(start, 0);
		Queue<At> todo = new ArrayDeque<>(List.of(start));
		while (!todo.isEmpty()) {
			At at = todo.remove();
			for (At next : next(at)) {
				if (!walks.containsKey(next)) {
					walks.put(next, walks.get(at) + geometry.design().pitch());
					todo.add(next);
				}
			}
		}
		return walks;
	}

	/** The way from the globe's hall, in blocks. */
	public int walk(At cell) {
		return walks.getOrDefault(cell, Integer.MAX_VALUE);
	}

	public int longestWalk() {
		return walks.values().stream().mapToInt(Integer::intValue).max().orElse(0);
	}

	/** The rooms (3 × 3 cells each), in a fixed order. */
	public List<Placed> rooms() {
		return pieces.stream().filter(p -> p.piece().kind() == MazeDesign.Kind.ROOM)
				.sorted(java.util.Comparator.comparingInt((Placed p) -> p.cell().x()).thenComparingInt(p -> p.cell().z()))
				.toList();
	}

	/** The cells a piece covers, in a fixed order. */
	public static List<At> cellsOf(Placed piece) {
		List<At> cells = new ArrayList<>();
		for (int x = 0; x < piece.cellsX(); x++) {
			for (int z = 0; z < piece.cellsZ(); z++) {
				cells.add(new At(piece.cell().x() + x, piece.cell().z() + z));
			}
		}
		return cells;
	}

	/** The cell a block of the grid is in (a seam counts to the cell west or north of it); empty outside the cells. */
	public Optional<At> cellAt(int x, int z) {
		int pitch = geometry.design().pitch();
		int u = x - geometry.corner().x() - 1;
		int v = z - geometry.corner().z() - 1;
		int n = geometry.design().gridCells();
		if (u < 0 || v < 0 || u >= n * pitch || v >= n * pitch) {
			return Optional.empty();
		}
		return Optional.of(new At(u / pitch, v / pitch));
	}

	/**
	 * The spot in the middle of the piece over this block of the grid: a room's middle cell, or the cell itself for
	 * a one-cell piece. Empty outside the cells, or where a piece has no spot there.
	 */
	public Optional<Cell> middleOfPieceAt(int x, int z) {
		Optional<Placed> placed = cellAt(x, z).map(byCell::get);
		if (placed.isEmpty()) {
			return Optional.empty();
		}
		Placed piece = placed.get();
		At middle = new At(piece.cell().x() + piece.cellsX() / 2, piece.cell().z() + piece.cellsZ() / 2);
		for (At at : List.of(middle, cellAt(x, z).orElseThrow())) {
			if (byCell.get(at) == piece && hasSpot(at)) {
				return Optional.of(spot(at));
			}
		}
		return Optional.empty();
	}

	private boolean hasSpot(At cell) {
		Placed placed = byCell.get(cell);
		MazeDesign.Piece piece = placed.piece();
		int x = cell.x() - placed.cell().x();
		int z = cell.z() - placed.cell().z();
		int ownX = placed.turn().backX(x, z, piece.cellsX(), piece.cellsZ());
		int ownZ = placed.turn().backZ(x, z, piece.cellsX(), piece.cellsZ());
		return piece.spots().stream().anyMatch(s -> s.cellX() == ownX && s.cellZ() == ownZ);
	}

	/** Plain cells with one way out. */
	public List<At> deadEnds() {
		return byCell.entrySet().stream().filter(e -> e.getValue().piece().kind() == MazeDesign.Kind.DEAD_END)
				.map(Map.Entry::getKey).sorted(java.util.Comparator.comparingInt(At::x).thenComparingInt(At::z)).toList();
	}

	/** Where one can stand in the cell, nearest its middle: feet, in the world. */
	public Cell spot(At cell) {
		MazeDesign.Spot spot = spotOf(cell);
		Placed placed = byCell.get(cell);
		MazeDesign.Piece piece = placed.piece();
		int pitch = geometry.design().pitch();
		int sx = piece.sizeX(pitch);
		int sz = piece.sizeZ(pitch);
		BlockLocation corner = geometry.cellCorner(placed.cell());
		return new Cell(corner.x() + placed.turn().x(spot.x(), spot.z(), sx, sz), corner.y() + spot.y(),
				corner.z() + placed.turn().z(spot.x(), spot.z(), sx, sz));
	}

	/** Whether there are 3 × 3 × 3 free blocks round the spot. */
	public boolean isWide(At cell) {
		return spotOf(cell).wide();
	}

	private MazeDesign.Spot spotOf(At cell) {
		Placed placed = byCell.get(cell);
		MazeDesign.Piece piece = placed.piece();
		// Which of the piece's own cells this is, before the turn.
		int x = cell.x() - placed.cell().x();
		int z = cell.z() - placed.cell().z();
		int ownX = placed.turn().backX(x, z, piece.cellsX(), piece.cellsZ());
		int ownZ = placed.turn().backZ(x, z, piece.cellsX(), piece.cellsZ());
		return piece.spots().stream().filter(s -> s.cellX() == ownX && s.cellZ() == ownZ).findFirst().orElseThrow();
	}

	/** Rows of the grid for tests and logs: the piece kinds' first letters, lower case for snow. */
	public String picture() {
		StringBuilder picture = new StringBuilder();
		int n = geometry.design().gridCells();
		for (int z = 0; z < n; z++) {
			for (int x = 0; x < n; x++) {
				MazeDesign.Piece piece = byCell.get(new At(x, z)).piece();
				char c = switch (piece.kind()) {
					case HALL -> 'H';
					case CORNER -> 'C';
					case T -> 'T';
					case CROSS -> 'X';
					case DEAD_END -> 'D';
					case ROOM -> 'R';
					case EXIT -> 'E';
					case CONNECTION -> '=';
				};
				picture.append(piece.section() == MazeDesign.Section.SNOW ? Character.toLowerCase(c) : c);
			}
			picture.append('\n');
		}
		return picture.toString();
	}
}
