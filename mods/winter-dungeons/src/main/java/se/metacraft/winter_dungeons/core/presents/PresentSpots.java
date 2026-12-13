package se.metacraft.winter_dungeons.core.presents;

import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.ArrayList;
import java.util.List;

/** The spots for presents an admin marked (SPEC.md section 16), number 1 first. */
public final class PresentSpots {
	/** Closer ones would be collected together. */
	private static final double CLOSEST = 1;

	private PresentSpots() {
	}

	public static List<Point> with(List<Point> spots, Point spot) throws DungeonException {
		for (int i = 0; i < spots.size(); i++) {
			if (distance(spots.get(i), spot) < CLOSEST) {
				throw new DungeonException("Present spot " + (i + 1) + " is there already");
			}
		}
		List<Point> changed = new ArrayList<>(spots);
		changed.add(spot);
		return changed;
	}

	/** @param number from 1; those after it move up */
	public static List<Point> without(List<Point> spots, int number) throws DungeonException {
		if (number < 1 || number > spots.size()) {
			throw new DungeonException("There is no present spot " + number);
		}
		List<Point> changed = new ArrayList<>(spots);
		changed.remove(number - 1);
		return changed;
	}

	private static double distance(Point a, Point b) {
		return !a.dimension().equals(b.dimension()) ? Double.POSITIVE_INFINITY
				: Math.hypot(Math.hypot(a.x() - b.x(), a.y() - b.y()), a.z() - b.z());
	}
}
