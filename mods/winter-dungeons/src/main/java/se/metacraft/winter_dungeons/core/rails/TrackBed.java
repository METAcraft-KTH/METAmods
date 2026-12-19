package se.metacraft.winter_dungeons.core.rails;

import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.geometry.Side;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.OptionalInt;
import java.util.Queue;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Ways rails can be laid over the track bed (SPEC.md section 16): in four directions, each step at most one up or
 * down. Like vanilla rails, one that climbs is straight, and climbs to one side only.
 */
public final class TrackBed {
	/** At a place, reached from {@code came}'s opposite side, having risen {@code rise}; {@code came} is null at the start. */
	private record At(Cell cell, Side came, int rise) {
	}

	private record Reached(At at, int steps) {
	}

	private TrackBed() {
	}

	/**
	 * The starts, and every place connected with one of them.
	 *
	 * @param bed whether a rail can lie there
	 */
	public static Set<Cell> connected(Predicate<Cell> bed, Collection<Cell> starts) {
		Set<Cell> found = new LinkedHashSet<>(starts);
		Queue<Cell> open = new ArrayDeque<>(starts);
		while (!open.isEmpty()) {
			Cell cell = open.remove();
			for (Side side : Side.values()) {
				for (int rise = -1; rise <= 1; rise++) {
					Cell next = cell.beside(side, rise);
					if (!found.contains(next) && bed.test(next)) {
						found.add(next);
						open.add(next);
					}
				}
			}
		}
		return found;
	}

	/**
	 * The length of the shortest way, in rails laid (the one at {@code from} isn't counted).
	 *
	 * @param bed whether a rail can lie there
	 */
	public static OptionalInt way(Predicate<Cell> bed, Cell from, Cell to) {
		if (!bed.test(from) || !bed.test(to)) {
			return OptionalInt.empty();
		}
		Queue<Reached> open = new ArrayDeque<>();
		Set<At> seen = new HashSet<>();
		At start = new At(from, null, 0);
		open.add(new Reached(start, 0));
		seen.add(start);
		while (!open.isEmpty()) {
			Reached reached = open.remove();
			At at = reached.at;
			if (at.cell.equals(to)) {
				return OptionalInt.of(reached.steps);
			}
			for (Side side : Side.values()) {
				for (int rise = -1; rise <= 1; rise++) {
					At next = new At(at.cell.beside(side, rise), side, rise);
					if (canGoOn(at, side, rise) && bed.test(next.cell) && seen.add(next)) {
						open.add(new Reached(next, reached.steps + 1));
					}
				}
			}
		}
		return OptionalInt.empty();
	}

	/**
	 * The shortest way to each of the targets that can be reached, in one search (see {@link #way}).
	 *
	 * @param bed whether a rail can lie there
	 */
	public static java.util.Map<Cell, Integer> ways(Predicate<Cell> bed, Cell from, Collection<Cell> targets) {
		java.util.Map<Cell, Integer> found = new java.util.HashMap<>();
		Set<Cell> wanted = new HashSet<>(targets);
		if (!bed.test(from)) {
			return found;
		}
		wanted.removeIf(cell -> !bed.test(cell));
		Queue<Reached> open = new ArrayDeque<>();
		Set<At> seen = new HashSet<>();
		At start = new At(from, null, 0);
		open.add(new Reached(start, 0));
		seen.add(start);
		while (!open.isEmpty() && found.size() < wanted.size()) {
			Reached reached = open.remove();
			At at = reached.at;
			if (wanted.contains(at.cell)) {
				found.putIfAbsent(at.cell, reached.steps);
			}
			for (Side side : Side.values()) {
				for (int rise = -1; rise <= 1; rise++) {
					At next = new At(at.cell.beside(side, rise), side, rise);
					if (canGoOn(at, side, rise) && bed.test(next.cell) && seen.add(next)) {
						open.add(new Reached(next, reached.steps + 1));
					}
				}
			}
		}
		return found;
	}

	/** Whether one rail can lead from where the way came from to that side. */
	private static boolean canGoOn(At at, Side side, int rise) {
		if (at.came == null) {
			return true;
		}
		if (side == at.came.opposite()) {
			return false;
		}
		boolean climbsBack = at.rise < 0;
		boolean climbsOn = rise > 0;
		return !(climbsBack && climbsOn) && (!(climbsBack || climbsOn) || side == at.came);
	}
}
