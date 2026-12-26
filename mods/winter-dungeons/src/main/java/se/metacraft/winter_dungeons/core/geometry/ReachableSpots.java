package se.metacraft.winter_dungeons.core.geometry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Standing places found by walking from an entrance, from which one can also walk back (SPEC.md section 16): in four
 * directions, a step up of 1, a drop of at most 3, no jumps over gaps. A spot is one of them with nothing in it, off
 * the track bed and not the entrance itself.
 */
public final class ReachableSpots {
	private static final int DEEPEST_DROP = 3;
	/** Different random orders tried before settling for fewer spots than asked for. */
	private static final int ATTEMPTS = 20;
	/** How far (in places looked at) a way around an obstacle may lead. */
	private static final int DETOUR = 300;

	/** Every reachable place, with where one can go from there in one step. */
	private final Map<Cell, List<Cell>> steps;
	private final Map<Cell, List<Cell>> stepsBack = new HashMap<>();
	private final List<Cell> spots;
	/** Whether a spot can be walked around when it is the only obstacle; looked at when needed. */
	private final Map<Cell, Boolean> roomAround = new HashMap<>();

	private ReachableSpots(Map<Cell, List<Cell>> steps, List<Cell> spots) {
		this.steps = steps;
		this.spots = spots;
		steps.forEach((from, next) -> next.forEach(to -> stepsBack.computeIfAbsent(to, t -> new ArrayList<>()).add(from)));
	}

	/** @param entrance the block somebody standing there has their feet in, or the one they stand on */
	public static ReachableSpots search(Ground ground, Cell entrance) {
		Cell start = canStandAt(ground, entrance) ? entrance : above(entrance, 1);
		if (!canStandAt(ground, start)) {
			return new ReachableSpots(Map.of(), List.of());
		}
		Map<Cell, List<Cell>> forward = new HashMap<>();
		Map<Cell, List<Cell>> backward = new HashMap<>();
		Queue<Cell> open = new ArrayDeque<>(List.of(start));
		forward.put(start, List.of());
		while (!open.isEmpty()) {
			Cell from = open.remove();
			List<Cell> next = stepsFrom(ground, from);
			forward.put(from, next);
			for (Cell to : next) {
				backward.computeIfAbsent(to, t -> new ArrayList<>()).add(from);
				if (forward.putIfAbsent(to, List.of()) == null) {
					open.add(to);
				}
			}
		}
		Set<Cell> andBack = reach(start, at -> backward.getOrDefault(at, List.of()), at -> true, Integer.MAX_VALUE);
		Map<Cell, List<Cell>> steps = new LinkedHashMap<>();
		andBack.forEach(at -> steps.put(at, forward.get(at).stream().filter(andBack::contains).toList()));
		List<Cell> spots = andBack.stream().filter(at -> !at.equals(start) && ground.at(at) == Ground.Kind.AIR
						&& !ground.isTrackBed(above(at, -1)))
				.sorted(Comparator.comparingInt(Cell::x).thenComparingInt(Cell::z).thenComparingInt(Cell::y)).toList();
		return new ReachableSpots(steps, spots);
	}

	/** One can't stand at the entrance. */
	public boolean isEmpty() {
		return steps.isEmpty();
	}

	/** Whether one can walk to this place and back. */
	public boolean isReachable(Cell place) {
		return steps.containsKey(place);
	}

	/** Whether something lying on the spot is out of the way: every way over it also leads around it. */
	public boolean isAside(Cell spot) {
		return steps.containsKey(spot) && roomAround.computeIfAbsent(spot, s -> canBeWalkedAround(s, Set.of()));
	}

	/** Every spot, in a fixed order. */
	public List<Cell> all() {
		return spots;
	}

	/** Random spots at least {@code spacing} apart, for what one can walk through. Fewer if there is no more room. */
	public List<Cell> choose(int count, double spacing, Random random) {
		return choose(count, spacing, random, (spot, chosen) -> true);
	}

	/**
	 * Like {@link #choose}, only on allowed spots, and closer together if that is what it takes to have them all. Fewer
	 * only if there aren't enough spots.
	 */
	public List<Cell> chooseAll(int count, double spacing, Predicate<Cell> allowed, Random random) {
		Rule rule = (spot, chosen) -> allowed.test(spot);
		List<Cell> best = choose(count, spacing, random, rule);
		for (double closer = spacing / 2; best.size() < count && closer > 0.5; closer /= 2) {
			List<Cell> chosen = choose(count, closer, random, rule);
			best = chosen.size() > best.size() ? chosen : best;
		}
		return best.size() < count ? choose(count, 0, random, rule) : best;
	}

	/** Like {@link #choose}, for what stands in the way: none of them, nor several together, close a way. */
	public List<Cell> chooseObstacles(int count, double spacing, Random random) {
		return choose(count, spacing, random, (spot, chosen) ->
				roomAround.computeIfAbsent(spot, s -> canBeWalkedAround(s, Set.of())) && canBeWalkedAround(spot, chosen));
	}

	private interface Rule {
		boolean allows(Cell spot, Collection<Cell> chosen);
	}

	private List<Cell> choose(int count, double spacing, Random random, Rule rule) {
		List<Cell> order = new ArrayList<>(spots);
		List<Cell> best = List.of();
		for (int attempt = 0; attempt <= ATTEMPTS && best.size() < count; attempt++) {
			if (attempt == ATTEMPTS) {
				order = spots; // packs them tightly
			} else {
				Collections.shuffle(order, random);
			}
			List<Cell> chosen = choose(order, count, spacing, rule);
			if (chosen.size() > best.size()) {
				best = chosen;
			}
		}
		return best;
	}

	private static List<Cell> choose(List<Cell> order, int count, double spacing, Rule rule) {
		Set<Cell> chosen = new LinkedHashSet<>();
		for (Cell spot : order) {
			if (chosen.size() == count) {
				break;
			}
			if (chosen.stream().allMatch(other -> other.distanceTo(spot) >= spacing) && rule.allows(spot, chosen)) {
				chosen.add(spot);
			}
		}
		return List.copyOf(chosen);
	}

	/** Whether every way over this place also leads around it, and around the obstacles there are already. */
	private boolean canBeWalkedAround(Cell spot, Collection<Cell> obstacles) {
		Predicate<Cell> free = at -> !at.equals(spot) && !obstacles.contains(at);
		Set<Cell> after = new HashSet<>(steps.get(spot));
		after.removeIf(free.negate());
		for (Cell before : stepsBack.getOrDefault(spot, List.of())) {
			if (free.test(before) && !reach(before, steps::get, free, DETOUR).containsAll(after)) {
				return false;
			}
		}
		return true;
	}

	private interface Steps {
		Collection<Cell> from(Cell at);
	}

	private static Set<Cell> reach(Cell start, Steps steps, Predicate<Cell> allowed, int limit) {
		Set<Cell> reached = new LinkedHashSet<>(List.of(start));
		Queue<Cell> open = new ArrayDeque<>(List.of(start));
		while (!open.isEmpty() && reached.size() < limit) {
			for (Cell next : steps.from(open.remove())) {
				if (allowed.test(next) && reached.add(next)) {
					open.add(next);
				}
			}
		}
		return reached;
	}

	private static List<Cell> stepsFrom(Ground ground, Cell from) {
		List<Cell> steps = new ArrayList<>(4);
		for (Side side : Side.values()) {
			Cell up = from.beside(side, 1);
			if (canStandAt(ground, up) && isFree(ground, above(from, 2))) {
				steps.add(up);
				continue;
			}
			for (int drop = 0; drop <= DEEPEST_DROP; drop++) {
				Cell to = from.beside(side, -drop);
				if (canStandAt(ground, to)) {
					steps.add(to);
					break;
				}
				// To fall on, the body has to fit through here.
				if (!isFree(ground, to) || !isFree(ground, above(to, 1))) {
					break;
				}
			}
		}
		return steps;
	}

	private static boolean canStandAt(Ground ground, Cell at) {
		Ground.Kind feet = ground.at(at);
		boolean stands = feet == Ground.Kind.LOW
				|| (feet == Ground.Kind.AIR || feet == Ground.Kind.PASSABLE) && ground.at(above(at, -1)) == Ground.Kind.SOLID;
		return stands && isFree(ground, above(at, 1));
	}

	private static boolean isFree(Ground ground, Cell at) {
		Ground.Kind kind = ground.at(at);
		return kind == Ground.Kind.AIR || kind == Ground.Kind.PASSABLE;
	}

	private static Cell above(Cell cell, int by) {
		return new Cell(cell.x(), cell.y() + by, cell.z());
	}
}
