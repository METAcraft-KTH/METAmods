package se.metacraft.winter_dungeons.core.maze;

import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.geometry.HiddenSpots;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.maze.MazeLayout.At;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Where a maze's ornaments lie and its mobs appear (SPEC.md section 16, Room 4): one per cell, at its spot. */
public final class MazePlaces {
	/** How much closer things may be when there is no more room otherwise. */
	private static final double CLOSER = 0.75;
	/** Wide cells have 3 × 3 × 3 free blocks round their spot, the others at least 1 × 2 × 1. */
	private static final int WIDE = 3;
	private static final int NARROW = 1;
	/** About how high the pieces are inside. */
	static final int ROOM_HEIGHT = 7;
	/** Presents there only if there is nowhere else. */
	private static final int PASSED = -100;

	/** In blocks. */
	public record MobSize(double width, double height) {
		/** Whether there are places for it at all. */
		public boolean fits() {
			return fits(WIDE);
		}

		private boolean fits(int room) {
			// Pieces are high inside; a narrow spot has at least 2 free blocks above the floor.
			return width <= room && height <= (room == WIDE ? ROOM_HEIGHT : 2);
		}
	}

	/** What kind of mob may appear. */
	public record MobType(String id, int weight, MobSize size) {
	}

	/**
	 * Where a mob appears.
	 *
	 * @param at its feet
	 */
	public record Mob(MobType type, At cell, Point at) {
	}

	private MazePlaces() {
	}

	/**
	 * A cell for each ornament (user, 2026-12-05): first one in each room, never two in a room, in a random cell of it;
	 * the rest in dead ends, the farthest allowed one first, spaced apart if there is room. Only when there are no more
	 * dead ends anywhere else, and never in the globe's hall or the exit. Always as many as asked for; only if there are
	 * more than cells do some lie together.
	 *
	 * @param farthest the longest way to one outside the rooms, as a share of the maze's longest
	 * @param spacing  in blocks
	 */
	public static List<At> ornaments(MazeLayout layout, int count, double farthest, double spacing, Random random) {
		double limit = layout.longestWalk() * farthest;
		int n = layout.geometry().design().gridCells();
		Set<At> fixed = Set.of(layout.starter().cell(n), layout.exit().cell(n));
		Set<At> inRooms = new java.util.HashSet<>();
		layout.rooms().forEach(room -> inRooms.addAll(MazeLayout.cellsOf(room)));
		Set<At> chosen = new LinkedHashSet<>();
		List<MazeLayout.Placed> rooms = new ArrayList<>(layout.rooms());
		Collections.shuffle(rooms, random);
		for (MazeLayout.Placed room : rooms.subList(0, Math.min(count, rooms.size()))) {
			List<At> cells = MazeLayout.cellsOf(room);
			chosen.add(cells.get(random.nextInt(cells.size())));
		}
		List<At> all = shuffled(layout.cells().stream().filter(cell -> !fixed.contains(cell) && !inRooms.contains(cell))
				.toList(), random);
		List<At> near = all.stream().filter(cell -> layout.walk(cell) <= limit).toList();
		List<At> allEnds = shuffled(layout.deadEnds().stream().filter(cell -> !fixed.contains(cell)).toList(), random);
		List<At> ends = allEnds.stream().filter(cell -> layout.walk(cell) <= limit).toList();
		if (chosen.size() < count) {
			(ends.isEmpty() ? near : ends).stream().max(Comparator.comparingInt(layout::walk)).ifPresent(chosen::add);
		}
		for (List<At> from : List.of(ends, allEnds, near, all)) {
			add(layout, chosen, from, count - chosen.size(), spacing);
		}
		List<At> places = new ArrayList<>(chosen);
		List<At> again = allEnds.isEmpty() ? all : allEnds;
		for (int i = 0; places.size() < count && !again.isEmpty(); i++) {
			places.add(again.get(i % again.size()));
		}
		return List.copyOf(places.subList(0, Math.min(count, places.size())));
	}

	/** Adds cells, with ever less space between them. Returns whether there were enough. */
	private static boolean add(MazeLayout layout, Set<At> chosen, List<At> from, int count, double spacing) {
		int wanted = chosen.size() + count;
		int pitch = layout.geometry().design().pitch();
		for (double space = spacing; chosen.size() < wanted; space *= CLOSER) {
			boolean any = space < pitch; // then only that nothing is there yet
			for (At cell : from) {
				if (chosen.size() < wanted && !chosen.contains(cell) && (any || isApart(pitch, chosen, cell, space))) {
					chosen.add(cell);
				}
			}
			if (any) {
				break;
			}
		}
		return chosen.size() >= wanted;
	}

	/**
	 * Where mobs appear: {@code perRoom} in each room, in different cells of it; then {@code count} in the other cells,
	 * where they fit, spaced apart (closer if there is no room), each type as often as its weight says. Fewer than asked
	 * for only if there isn't a cell for each. Never in the exit, nor near the globe.
	 *
	 * @param spacing     in blocks
	 * @param starterWalk the least way from the globe's hall, in blocks
	 */
	public static List<Mob> mobs(MazeLayout layout, int count, int perRoom, List<MobType> types, double spacing,
			double starterWalk, Random random) {
		return mobs(layout, count, perRoom, types, spacing, starterWalk, 1, random);
	}

	/** How far apart the mobs of a pack stand, in blocks, around their cell's middle. */
	private static final double PACK_SPREAD = 0.7;

	/**
	 * The same, but on each of the {@code count} places outside the rooms a pack of 1 to {@code mostPack} mobs
	 * (user, 2026-12-12), each of a type picked as before, standing a little apart.
	 */
	public static List<Mob> mobs(MazeLayout layout, int count, int perRoom, List<MobType> types, double spacing,
			double starterWalk, int mostPack, Random random) {
		int pitch = layout.geometry().design().pitch();
		List<MobType> possible = types.stream().filter(type -> type.size().fits()).toList();
		List<Mob> mobs = new ArrayList<>();
		Set<At> taken = new LinkedHashSet<>();
		Set<At> inRooms = new java.util.HashSet<>();
		for (MazeLayout.Placed room : layout.rooms()) {
			List<At> cells = MazeLayout.cellsOf(room);
			inRooms.addAll(cells);
			List<At> free = shuffled(cells.stream().filter(cell -> layout.walk(cell) >= starterWalk).toList(), random);
			for (int i = 0; i < perRoom && !possible.isEmpty() && !free.isEmpty(); i++) {
				MobType type = pick(possible, random);
				free.stream().filter(cell -> type.size().fits(room(layout, cell))).findFirst().ifPresent(cell -> {
					free.remove(cell);
					taken.add(cell);
					mobs.add(mob(layout, type, cell));
				});
			}
		}
		List<At> free = shuffled(layout.cells().stream().filter(cell -> layout.walk(cell) >= starterWalk
				&& !inRooms.contains(cell) && layout.pieceAt(cell).piece().kind() != MazeDesign.Kind.EXIT).toList(), random);
		int wanted = mobs.size() + count;
		List<At> packs = new ArrayList<>();
		double space = spacing;
		while (mobs.size() < wanted && !possible.isEmpty() && space >= pitch) {
			MobType type = pick(possible, random);
			At place = null;
			while (place == null && space >= pitch) {
				double apart = space;
				place = free.stream().filter(cell -> type.size().fits(room(layout, cell)) && isApart(pitch, taken, cell, apart))
						.findFirst().orElse(null);
				if (place == null) {
					space = closer(pitch, space);
				}
			}
			if (place != null) {
				free.remove(place);
				taken.add(place);
				mobs.add(mob(layout, type, place));
				packs.add(place);
			}
		}
		for (At place : packs) {
			int more = random.nextInt(Math.max(1, mostPack));
			for (int i = 0; i < more; i++) {
				List<MobType> fitting = possible.stream().filter(t -> t.size().fits(room(layout, place))).toList();
				if (fitting.isEmpty()) {
					break;
				}
				Mob first = mob(layout, pick(fitting, random), place);
				double angle = 2 * Math.PI * (i + random.nextDouble() * 0.5) / Math.max(1, more);
				Point at = first.at();
				mobs.add(new Mob(first.type(), place, new Point(at.dimension(), at.x() + PACK_SPREAD * Math.cos(angle),
						at.y(), at.z() + PACK_SPREAD * Math.sin(angle), 0f, 0f)));
			}
		}
		return mobs;
	}

	private static Mob mob(MazeLayout layout, MobType type, At cell) {
		Cell spot = layout.spot(cell);
		return new Mob(type, cell, new Point(layout.geometry().corner().dimension(), spot.x() + 0.5, spot.y(),
				spot.z() + 0.5, 0f, 0f));
	}

	/**
	 * For presents ({@link HiddenSpots}): the cell a spot is in, and how out of the way its piece is. Dead ends most,
	 * then rooms and corners; the globe's hall and the exit are where everybody passes.
	 */
	public static HiddenSpots.Places presentPlaces(MazeLayout layout) {
		int n = layout.geometry().design().gridCells();
		Set<At> passed = Set.of(layout.starter().cell(n), layout.exit().cell(n));
		return new HiddenSpots.Places() {
			@Override
			public Object cellOf(Cell spot) {
				return layout.cellAt(spot.x(), spot.z()).<Object>map(at -> at).orElse(spot);
			}

			@Override
			public int bonus(Cell spot) {
				return layout.cellAt(spot.x(), spot.z()).map(at -> passed.contains(at) ? PASSED
						: switch (layout.pieceAt(at).piece().kind()) {
							case DEAD_END -> 6;
							case ROOM -> 3;
							case CORNER -> 2;
							case T -> 1;
							default -> 0;
						}).orElse(0);
			}
		};
	}

	private static int room(MazeLayout layout, At cell) {
		return layout.isWide(cell) ? WIDE : NARROW;
	}

	/** Neighbouring cells are the last thing tried. */
	private static double closer(int pitch, double space) {
		return space > pitch ? Math.max(pitch, space * CLOSER) : 0;
	}

	private static MobType pick(List<MobType> types, Random random) {
		int left = random.nextInt(types.stream().mapToInt(MobType::weight).sum());
		for (MobType type : types) {
			left -= type.weight();
			if (left < 0) {
				return type;
			}
		}
		throw new IllegalStateException("weights must be positive");
	}

	private static boolean isApart(int pitch, Set<At> others, At cell, double spacing) {
		return others.stream().allMatch(other -> pitch * Math.hypot(other.x() - cell.x(), other.z() - cell.z()) >= spacing);
	}

	private static List<At> shuffled(Collection<At> cells, Random random) {
		List<At> shuffled = new ArrayList<>(cells);
		// The same seed gives the same places.
		shuffled.sort(Comparator.comparingInt(At::x).thenComparingInt(At::z));
		Collections.shuffle(shuffled, random);
		return shuffled;
	}
}
