package se.metacraft.winter_dungeons.core.village;

import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.geometry.Turn;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;

/**
 * A village of the user's pieces for one Run of Room 1 (SPEC.md section 18), different every Run (user, 2026-12-11:
 * "a bit better ... a path in the village"):
 *
 * <ul>
 * <li>a winding main street from the cart start to where the way up to the gate begins, with a square on it and the
 * well in the square;</li>
 * <li>side streets off it, alternately to either side; at the end of each a fuel station of the cart, so its way zigzags
 * through the village;</li>
 * <li>every house once, facing a street, with a path to it; other pieces near the houses; lamp posts along the streets.</li>
 * </ul>
 * Pieces stand on open level ground, apart, and away from the cart's stops; streets go over open ground only.
 */
public final class VillagePlan {
	/** Free ground between a house and anything else, and between other pieces. */
	static final int HOUSE_GAP = 2;
	static final int GAP = 2;
	/** Free ground round a stop of the cart. */
	static final int STOP_CLEARANCE = 4;
	/** Free ground along the area's sides. */
	static final int EDGE = 2;
	static final int LAMPS = 20;
	/**
	 * Houses in a village (user, 2026-12-11: larger; later the same day: still "very empty", more houses): some of the
	 * user's houses more than once. As many as fit.
	 */
	static final int HOUSES = 20;
	static final int MOST_OF_ONE_HOUSE = 5;
	static final int AMBIENCE = 14;
	/** How much the ground under a piece may differ: it stands on the highest, foundations fill the rest. */
	static final int UNEVEN = 1;
	/** Lanes off the main street without a station (at least two, for houses to face), for a village that looks different every time. */
	static final int MOST_LANES = 4;
	/** How far apart lamp posts are, at least. */
	static final double LAMP_SPACING = 9;
	/** A house's front is at most this far from a street: a footpath leads there (second-row houses too). */
	static final int FRONT_REACH = 14;
	/** Other pieces stand at most this far from a house. */
	static final int NEAR_HOUSE = 9;
	/** Half a street's width (a street is 3 wide). */
	static final int STREET = 1;
	static final int SQUARE = 4;
	/** How far the main street winds to either side. */
	static final int WIND = 14;
	static final int SIDE_STREET_LEAST = 14;
	static final int SIDE_STREET_MOST = 24;
	/**
	 * Fuel stations besides those at the side streets' ends, on streets between the houses (user, 2026-12-11: more
	 * fuel stations for more ways to choose; more side streets would leave no room for houses).
	 */
	static final int EXTRA_STATIONS = 3;
	private static final String WELL = "well";
	private static final int TRIES = 1500;

	/** The ground as it is without a village. */
	public interface Terrain {
		/** The height of the ground's top block where a piece may stand (open, level ground), empty elsewhere. */
		OptionalInt ground(int x, int z);
	}

	/** Where pieces may stand, inclusive. */
	public record Area(int minX, int minZ, int maxX, int maxZ) {
		boolean holds(int x, int z, int margin) {
			return x >= minX + margin && x <= maxX - margin && z >= minZ + margin && z <= maxZ - margin;
		}
	}

	/** A column of the ground. */
	public record Column(int x, int z) {
	}

	/**
	 * The village.
	 *
	 * @param streets  where the ground's top block is a street (paths to the houses included)
	 * @param stations the cart's fuel stations at the side streets' ends (the block a rail lies in), in the order the
	 *                 cart passes them
	 */
	public record Village(List<Placed> pieces, Set<Column> streets, List<Cell> stations) {
		public Village {
			pieces = List.copyOf(pieces);
			streets = Set.copyOf(streets);
			stations = List.copyOf(stations);
		}

		public static final Village NONE = new Village(List.of(), Set.of(), List.of());
	}

	/**
	 * A piece as it stands.
	 *
	 * @param x       its lowest x once turned
	 * @param z       its lowest z once turned
	 * @param groundY the height of the ground it stands on (its pad's top block)
	 */
	public record Placed(VillageDesign.Piece piece, Turn turn, int x, int z, int groundY) {
		public int sizeX() {
			return turn.sizeX(piece.sizeX(), piece.sizeZ());
		}

		public int sizeZ() {
			return turn.sizeZ(piece.sizeX(), piece.sizeZ());
		}

		public int maxX() {
			return x + sizeX() - 1;
		}

		public int maxZ() {
			return z + sizeZ() - 1;
		}

		/** Whether the piece's box covers this column. */
		public boolean covers(int px, int pz) {
			return px >= x && px <= maxX() && pz >= z && pz <= maxZ();
		}

		/** How far apart along the ground the boxes are: 0 if they touch, less if they overlap. */
		int gapTo(int minX, int minZ, int maxX, int maxZ) {
			int dx = Math.max(0, Math.max(minX - maxX(), x - maxX));
			int dz = Math.max(0, Math.max(minZ - maxZ(), z - maxZ));
			return Math.max(dx, dz) - 1;
		}

		/** The way the front faces, in the world; empty for pieces without one. */
		Optional<Side> facing() {
			return piece.front().map(turn::apply);
		}

		/** The column in the middle of the front's edge, in the world. */
		Optional<Column> frontMiddle() {
			return piece.front().map(front -> {
				int lx = switch (front) {
					case WEST -> 0;
					case EAST -> piece.sizeX() - 1;
					default -> piece.sizeX() / 2;
				};
				int lz = switch (front) {
					case NORTH -> 0;
					case SOUTH -> piece.sizeZ() - 1;
					default -> piece.sizeZ() / 2;
				};
				return new Column(x + turn.x(lx, lz, piece.sizeX(), piece.sizeZ()),
						z + turn.z(lx, lz, piece.sizeX(), piece.sizeZ()));
			});
		}
	}

	private VillagePlan() {
	}

	/**
	 * @param cartStart where the cart starts: the main street begins there
	 * @param streetEnd where the way up to the gate begins (the first stop after the start): the main street ends there
	 * @param stops     where the cart starts, stops and ends, and where the party arrives: no piece comes near
	 * @param stations  how many side streets with a fuel station at the end
	 */
	public static Village plan(VillageDesign design, Area area, Terrain terrain, Cell cartStart, Cell streetEnd,
			Collection<Cell> stops, int stations, Random random) {
		Planner planner = new Planner(design, area, terrain, random);
		return planner.plan(cartStart, streetEnd, stops, stations);
	}

	private static final class Planner {
		private final VillageDesign design;
		private final Area area;
		private final Terrain terrain;
		private final Random random;
		private final Set<Column> streets = new LinkedHashSet<>();
		private final List<Placed> placed = new ArrayList<>();
		private final List<Cell> keepClear = new ArrayList<>();

		Planner(VillageDesign design, Area area, Terrain terrain, Random random) {
			this.design = design;
			this.area = area;
			this.terrain = terrain;
			this.random = random;
		}

		Village plan(Cell cartStart, Cell streetEnd, Collection<Cell> stops, int stationCount) {
			keepClear.addAll(stops);
			// The main street: start, two bends to either side, end.
			double sx = cartStart.x() + 0.5;
			double sz = cartStart.z() + 0.5;
			double ex = streetEnd.x() + 0.5;
			double ez = streetEnd.z() + 0.5;
			double length = Math.hypot(ex - sx, ez - sz);
			double px = length == 0 ? 0 : -(ez - sz) / length; // across the street
			double pz = length == 0 ? 0 : (ex - sx) / length;
			List<double[]> main = new ArrayList<>();
			main.add(new double[] {sx, sz});
			int bends = 2 + random.nextInt(3);
			for (int b = 1; b <= bends; b++) {
				double t = (double) b / (bends + 1);
				double off = (random.nextDouble() * 2 - 1) * WIND;
				main.add(clamp(sx + (ex - sx) * t + px * off, sz + (ez - sz) * t + pz * off));
			}
			main.add(new double[] {ex, ez});
			List<double[]> mainPoints = trace(main);
			mainPoints.forEach(p -> pave(p[0], p[1], STREET));

			// The square, with the well in it.
			double[] square = mainPoints.get((int) (mainPoints.size() * (0.4 + random.nextDouble() * 0.2)));
			pave(square[0], square[1], SQUARE);

			// Side streets, alternately to either side, each ending at a fuel station; and a lane or two without one.
			List<Cell> stations = new ArrayList<>();
			int side = random.nextBoolean() ? 1 : -1;
			for (int i = 0; i < stationCount; i++) {
				double from = 0.1 + 0.8 * (i + 0.5) / Math.max(1, stationCount) + (random.nextDouble() - 0.5) * 0.08;
				double[] anchor = mainPoints.get((int) Math.clamp(mainPoints.size() * from, 0, mainPoints.size() - 1));
				int reach = SIDE_STREET_LEAST + random.nextInt(SIDE_STREET_MOST - SIDE_STREET_LEAST + 1);
				Optional<Cell> station = sideStreet(anchor, px * side, pz * side, reach, SIDE_STREET_LEAST);
				station.ifPresent(stations::add);
				side = -side;
			}
			keepClear.addAll(stations);
			int lanes = 2 + random.nextInt(MOST_LANES - 1);
			for (int i = 0; i < lanes; i++) {
				double[] anchor = mainPoints.get(random.nextInt(mainPoints.size()));
				int dir = random.nextBoolean() ? 1 : -1;
				sideStreet(anchor, px * dir, pz * dir, SIDE_STREET_LEAST / 2 + random.nextInt(SIDE_STREET_LEAST), 4);
			}

			Optional<VillageDesign.Piece> wellLeft = placeWell(square);
			// Every house once first, then more of them at random, at most a few of each.
			List<VillageDesign.Piece> kinds = design.pieces(VillageDesign.Type.HOUSE);
			List<VillageDesign.Piece> houses = new ArrayList<>(kinds);
			Collections.shuffle(houses, random);
			while (houses.size() < HOUSES && !kinds.isEmpty()) {
				VillageDesign.Piece more = kinds.get(random.nextInt(kinds.size()));
				if (houses.stream().filter(more::equals).count() < MOST_OF_ONE_HOUSE) {
					houses.add(more);
				}
			}
			// The big ones first, while there is room for them.
			houses.sort(java.util.Comparator.comparingInt((VillageDesign.Piece p) -> p.sizeX() * p.sizeZ()).reversed());
			houses.forEach(this::placeHouse);
			wellLeft.ifPresent(this::placeNearHouse); // no room in the square: by a house instead
			List<Cell> all = new ArrayList<>(stops);
			all.addAll(stations);
			for (int i = 0; i < EXTRA_STATIONS; i++) {
				extraStation(all, square).ifPresent(station -> {
					stations.add(station);
					all.add(station);
					keepClear.add(station);
				});
			}
			List<VillageDesign.Piece> others = design.pieces(VillageDesign.Type.AMBIENCE).stream()
					.filter(p -> !p.name().equals(WELL)).toList();
			for (int i = 0; i < AMBIENCE && !others.isEmpty(); i++) {
				placeNearHouse(others.get(random.nextInt(others.size())));
			}
			List<VillageDesign.Piece> lamps = design.pieces(VillageDesign.Type.LIGHT);
			for (int i = 0; i < LAMPS && !lamps.isEmpty(); i++) {
				placeLamp(lamps.get(random.nextInt(lamps.size())));
			}
			return new Village(placed, streets, stations);
		}

		private double[] clamp(double x, double z) {
			int m = EDGE + SQUARE + 2;
			return new double[] {Math.clamp(x, area.minX() + m, area.maxX() - m), Math.clamp(z, area.minZ() + m,
					area.maxZ() - m)};
		}

		/** Points every half block along the line through these points. */
		private static List<double[]> trace(List<double[]> line) {
			List<double[]> points = new ArrayList<>();
			for (int i = 1; i < line.size(); i++) {
				double[] a = line.get(i - 1);
				double[] b = line.get(i);
				int steps = Math.max(1, (int) Math.ceil(Math.hypot(b[0] - a[0], b[1] - a[1]) * 2));
				for (int s = 0; s < steps; s++) {
					double t = (double) s / steps;
					points.add(new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t});
				}
			}
			points.add(line.getLast());
			return points;
		}

		/** Street on the open ground round a point. */
		private void pave(double x, double z, int radius) {
			int cx = (int) Math.floor(x);
			int cz = (int) Math.floor(z);
			for (int dx = -radius; dx <= radius; dx++) {
				for (int dz = -radius; dz <= radius; dz++) {
					boolean round = radius <= STREET || dx * dx + dz * dz <= radius * radius + 1;
					if (round && area.holds(cx + dx, cz + dz, EDGE) && terrain.ground(cx + dx, cz + dz).isPresent()) {
						streets.add(new Column(cx + dx, cz + dz));
					}
				}
			}
		}

		/**
		 * A station on a street, as far as can be from the other stops (at least a side street's least length), not in
		 * the square and with room round it.
		 */
		private Optional<Cell> extraStation(List<Cell> stops, double[] square) {
			Cell best = null;
			double bestDistance = SIDE_STREET_LEAST;
			List<Column> along = new ArrayList<>(streets);
			for (int attempt = 0; attempt < TRIES / 10 && !along.isEmpty(); attempt++) {
				Column at = along.get(random.nextInt(along.size()));
				OptionalInt ground = terrain.ground(at.x(), at.z());
				if (ground.isEmpty() || Math.hypot(at.x() + 0.5 - square[0], at.z() + 0.5 - square[1]) <= SQUARE + 2
						|| placed.stream().anyMatch(p -> p.gapTo(at.x(), at.z(), at.x(), at.z()) < STOP_CLEARANCE)) {
					continue;
				}
				Cell cell = new Cell(at.x(), ground.getAsInt() + 1, at.z());
				double nearest = stops.stream().mapToDouble(cell::distanceTo).min().orElse(Double.MAX_VALUE);
				// Not the farthest of all (that would always be the same corner): the first good one, a bit further.
				if (nearest >= bestDistance) {
					best = cell;
					bestDistance = nearest + random.nextInt(4);
				}
			}
			return Optional.ofNullable(best);
		}

		/** A side street from the main street; the station at its end, if it gets anywhere. */
		private Optional<Cell> sideStreet(double[] anchor, double dx, double dz, int reach, int least) {
			int last = 0;
			List<double[]> points = new ArrayList<>();
			for (int step = 1; step <= reach * 2; step++) {
				double x = anchor[0] + dx * step / 2.0;
				double z = anchor[1] + dz * step / 2.0;
				if (!area.holds((int) Math.floor(x), (int) Math.floor(z), EDGE + STREET + 2)
						|| terrain.ground((int) Math.floor(x), (int) Math.floor(z)).isEmpty()) {
					break;
				}
				points.add(new double[] {x, z});
				last = step;
			}
			if (last < least * 2) {
				return Optional.empty();
			}
			points.forEach(p -> pave(p[0], p[1], STREET));
			double[] end = points.getLast();
			int x = (int) Math.floor(end[0]);
			int z = (int) Math.floor(end[1]);
			return Optional.of(new Cell(x, terrain.ground(x, z).getAsInt() + 1, z));
		}

		/** The well in the square; returns it if there is no room there. */
		private Optional<VillageDesign.Piece> placeWell(double[] square) {
			return design.pieces(VillageDesign.Type.AMBIENCE).stream().filter(p -> p.name().equals(WELL)).findFirst()
					.filter(well -> {
						Turn turn = new Turn(random.nextInt(4));
						int sx = turn.sizeX(well.sizeX(), well.sizeZ());
						int sz = turn.sizeZ(well.sizeX(), well.sizeZ());
						int x = (int) Math.floor(square[0]) - sx / 2;
						int z = (int) Math.floor(square[1]) - sz / 2;
						OptionalInt ground = level(x, z, sx, sz);
						Placed candidate = ground.isPresent() ? new Placed(well, turn, x, z, ground.getAsInt()) : null;
						if (candidate != null && isApart(candidate) && isClearOfStops(candidate)) {
							placed.add(candidate);
							streets.removeIf(c -> candidate.covers(c.x(), c.z()));
							return false;
						}
						return true;
					});
		}

		/**
		 * Facing a street, with a path from its front to the street: first along the streets, a few blocks back from them
		 * (user, 2026-12-11: the village felt empty; houses at random spots seldom fit), then anywhere.
		 */
		private void placeHouse(VillageDesign.Piece house) {
			List<Column> along = new ArrayList<>(streets);
			for (int attempt = 0; attempt < TRIES && !along.isEmpty(); attempt++) {
				Column street = along.get(random.nextInt(along.size()));
				Turn turn = new Turn(random.nextInt(4));
				// Streets are wide: the nearest distance that leaves a path of a block or two.
				for (int back = 2; back <= 2 + 2 * STREET + 1; back++) {
					Optional<Placed> candidate = facingStreet(house, street, turn, back);
					if (candidate.isEmpty() || isOnStreet(candidate.get(), 1)) {
						continue;
					}
					Optional<List<Column>> path = pathToStreet(candidate.get());
					if (path.isPresent()) {
						placed.add(candidate.get());
						streets.addAll(path.get());
						return;
					}
				}
			}
			for (int attempt = 0; attempt < TRIES; attempt++) {
				Optional<Placed> candidate = candidate(house);
				if (candidate.isEmpty() || isOnStreet(candidate.get(), 1)) {
					continue;
				}
				Placed at = candidate.get();
				Optional<List<Column>> path = pathToStreet(at);
				if (path.isPresent()) {
					placed.add(at);
					streets.addAll(path.get());
					return;
				}
			}
		}

		/** The columns from the front's middle to the nearest street straight ahead; empty if there is none near. */
		private Optional<List<Column>> pathToStreet(Placed house) {
			Optional<Column> middle = house.frontMiddle();
			Optional<Side> facing = house.facing();
			if (middle.isEmpty()) {
				return Optional.of(List.of());
			}
			List<Column> path = new ArrayList<>();
			for (int k = 1; k <= FRONT_REACH; k++) {
				Column at = new Column(middle.get().x() + facing.get().dx() * k, middle.get().z() + facing.get().dz() * k);
				if (streets.contains(at)) {
					return k > 1 ? Optional.of(path) : Optional.empty(); // right on the street: no room in front
				}
				if (!area.holds(at.x(), at.z(), EDGE) || terrain.ground(at.x(), at.z()).isEmpty()
						|| placed.stream().anyMatch(p -> p.covers(at.x(), at.z()))) {
					return Optional.empty();
				}
				path.add(at);
			}
			return Optional.empty();
		}

		private void placeNearHouse(VillageDesign.Piece piece) {
			for (int attempt = 0; attempt < TRIES; attempt++) {
				Optional<Placed> candidate = candidate(piece);
				if (candidate.isPresent() && !isOnStreet(candidate.get(), 1) && isNearAHouse(candidate.get())) {
					placed.add(candidate.get());
					return;
				}
			}
		}

		private void placeLamp(VillageDesign.Piece lamp) {
			for (int attempt = 0; attempt < TRIES; attempt++) {
				Optional<Placed> candidate = candidate(lamp);
				if (candidate.isEmpty()) {
					continue;
				}
				Placed at = candidate.get();
				boolean apart = placed.stream().filter(p -> p.piece().type() == VillageDesign.Type.LIGHT)
						.allMatch(p -> Math.hypot(p.x() - at.x(), p.z() - at.z()) >= LAMP_SPACING);
				if (apart && !isOnStreet(at, 0) && isOnStreet(at, 1)) {
					placed.add(at);
					return;
				}
			}
		}

		/** The house so turned, its front's middle {@code back} blocks back from this street column. */
		private Optional<Placed> facingStreet(VillageDesign.Piece house, Column street, Turn turn, int back) {
			Side front = house.front().orElseThrow();
			Side facing = turn.apply(front);
			int lx = switch (front) {
				case WEST -> 0;
				case EAST -> house.sizeX() - 1;
				default -> house.sizeX() / 2;
			};
			int lz = switch (front) {
				case NORTH -> 0;
				case SOUTH -> house.sizeZ() - 1;
				default -> house.sizeZ() / 2;
			};
			int x = street.x() - facing.dx() * back - turn.x(lx, lz, house.sizeX(), house.sizeZ());
			int z = street.z() - facing.dz() * back - turn.z(lx, lz, house.sizeX(), house.sizeZ());
			int sx = turn.sizeX(house.sizeX(), house.sizeZ());
			int sz = turn.sizeZ(house.sizeX(), house.sizeZ());
			if (!area.holds(x, z, EDGE) || !area.holds(x + sx - 1, z + sz - 1, EDGE)) {
				return Optional.empty();
			}
			OptionalInt ground = level(x, z, sx, sz);
			if (ground.isEmpty()) {
				return Optional.empty();
			}
			Placed candidate = new Placed(house, turn, x, z, ground.getAsInt());
			return isApart(candidate) && isClearOfStops(candidate) ? Optional.of(candidate) : Optional.empty();
		}

		/** A random spot and turn on open level ground, apart from what stands and from the stops. */
		private Optional<Placed> candidate(VillageDesign.Piece piece) {
			Turn turn = new Turn(random.nextInt(4));
			int sx = turn.sizeX(piece.sizeX(), piece.sizeZ());
			int sz = turn.sizeZ(piece.sizeX(), piece.sizeZ());
			int spanX = area.maxX() - area.minX() + 1 - 2 * EDGE - sx;
			int spanZ = area.maxZ() - area.minZ() + 1 - 2 * EDGE - sz;
			if (spanX < 0 || spanZ < 0) {
				return Optional.empty();
			}
			int x = area.minX() + EDGE + random.nextInt(spanX + 1);
			int z = area.minZ() + EDGE + random.nextInt(spanZ + 1);
			OptionalInt ground = level(x, z, sx, sz);
			if (ground.isEmpty()) {
				return Optional.empty();
			}
			Placed candidate = new Placed(piece, turn, x, z, ground.getAsInt());
			return isApart(candidate) && isClearOfStops(candidate) ? Optional.of(candidate) : Optional.empty();
		}

		/** The ground's highest point if all of it is open and almost level there ({@link #UNEVEN}). */
		private OptionalInt level(int x0, int z0, int sx, int sz) {
			int lowest = Integer.MAX_VALUE;
			int highest = Integer.MIN_VALUE;
			for (int x = x0; x < x0 + sx; x++) {
				for (int z = z0; z < z0 + sz; z++) {
					OptionalInt here = terrain.ground(x, z);
					if (here.isEmpty()) {
						return OptionalInt.empty();
					}
					lowest = Math.min(lowest, here.getAsInt());
					highest = Math.max(highest, here.getAsInt());
				}
			}
			return highest - lowest <= UNEVEN ? OptionalInt.of(highest) : OptionalInt.empty();
		}

		private boolean isApart(Placed candidate) {
			for (Placed other : placed) {
				boolean house = candidate.piece().type() == VillageDesign.Type.HOUSE
						|| other.piece().type() == VillageDesign.Type.HOUSE;
				if (other.gapTo(candidate.x(), candidate.z(), candidate.maxX(), candidate.maxZ()) < (house ? HOUSE_GAP : GAP)) {
					return false;
				}
			}
			return true;
		}

		private boolean isClearOfStops(Placed candidate) {
			return keepClear.stream().allMatch(stop -> candidate.gapTo(stop.x(), stop.z(), stop.x(), stop.z())
					>= STOP_CLEARANCE);
		}

		/** Whether a street is within {@code margin} of the piece's box. */
		private boolean isOnStreet(Placed candidate, int margin) {
			for (int x = candidate.x() - margin; x <= candidate.maxX() + margin; x++) {
				for (int z = candidate.z() - margin; z <= candidate.maxZ() + margin; z++) {
					if (streets.contains(new Column(x, z))) {
						return true;
					}
				}
			}
			return false;
		}

		private boolean isNearAHouse(Placed candidate) {
			return placed.stream().filter(p -> p.piece().type() == VillageDesign.Type.HOUSE)
					.anyMatch(h -> h.gapTo(candidate.x(), candidate.z(), candidate.maxX(), candidate.maxZ()) <= NEAR_HOUSE);
		}
	}
}
