package se.metacraft.winter_dungeons.core.geometry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Spots for what has to be found rather than stumbled upon (user, 2026-12-05: the maze's presents): out of the way,
 * in nooks, corners and under things, in out-of-the-way parts of the maze. Only reachable spots, so one can always
 * get there and back.
 */
public final class HiddenSpots {
	/** How many of the best spots per present are drawn from, so it isn't always the same nooks. */
	private static final int POOL = 6;
	private static final int LEAST_POOL = 24;
	/** Something low overhead (a stair, a table, a ledge) hides a lot. */
	private static final int COVERED = 4;

	/** Which part of the maze a spot is in, and how out of the way that part is. */
	public interface Places {
		/** Equal for spots of the same part. */
		Object cellOf(Cell spot);

		int bonus(Cell spot);
	}

	private HiddenSpots() {
	}

	/**
	 * Up to {@code count} allowed spots: the most hidden ones first, one per cell of the maze and {@code spacing} apart
	 * while there are enough, then closer. Fewer only if there aren't enough spots.
	 */
	public static List<Cell> choose(ReachableSpots spots, Ground ground, Places places, int count, double spacing,
			Predicate<Cell> allowed, Random random) {
		Map<Cell, Integer> scores = new HashMap<>();
		List<Cell> candidates = new ArrayList<>(spots.all().stream().filter(allowed).toList());
		candidates.forEach(spot -> scores.put(spot, score(ground, spot) + places.bonus(spot)));
		Collections.shuffle(candidates, random); // ties in a random order
		candidates.sort(Comparator.comparingInt((Cell spot) -> scores.get(spot)).reversed());
		int pool = Math.min(candidates.size(), Math.max(LEAST_POOL, count * POOL));
		List<Cell> best = new ArrayList<>(candidates.subList(0, pool));
		Collections.shuffle(best, random);
		List<Cell> rest = candidates.subList(pool, candidates.size());
		Function<Cell, Object> cell = places::cellOf;
		List<Cell> chosen = new ArrayList<>();
		Set<Object> cells = new HashSet<>();
		// Ever less choosy: aside and apart in their own cells, then without the cells, then only aside.
		for (int pass = 0; pass < 3 && chosen.size() < count; pass++) {
			for (List<Cell> from : List.of(best, rest)) {
				for (Cell spot : from) {
					if (chosen.size() == count) {
						break;
					}
					boolean apart = pass == 2 || chosen.stream().allMatch(other -> other.distanceTo(spot) >= spacing);
					boolean ownCell = pass > 0 || !cells.contains(cell.apply(spot));
					if (!chosen.contains(spot) && apart && ownCell && spots.isAside(spot)) {
						chosen.add(spot);
						cells.add(cell.apply(spot));
					}
				}
			}
		}
		return List.copyOf(chosen);
	}

	/** Walls round the feet and the head, and anything just overhead. */
	static int score(Ground ground, Cell spot) {
		int score = 0;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (dx == 0 && dz == 0) {
					continue;
				}
				for (int dy = 0; dy <= 1; dy++) {
					if (isWall(ground.at(new Cell(spot.x() + dx, spot.y() + dy, spot.z() + dz)))) {
						score++;
					}
				}
			}
		}
		if (isWall(ground.at(new Cell(spot.x(), spot.y() + 2, spot.z())))) {
			score += COVERED;
		}
		return score;
	}

	private static boolean isWall(Ground.Kind kind) {
		return kind == Ground.Kind.SOLID || kind == Ground.Kind.BLOCKED;
	}
}
