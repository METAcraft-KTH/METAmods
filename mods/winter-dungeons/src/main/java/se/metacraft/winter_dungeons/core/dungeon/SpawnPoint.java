package se.metacraft.winter_dungeons.core.dungeon;

import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * A numbered place where {@code baseCount} mobs of {@code type} (an entity type id such as
 * {@code minecraft:zombie}) appear when {@code trigger} fires (SPEC.md section 7).
 */
public record SpawnPoint(int number, String trigger, String type, int baseCount, Point position) {

	/** @param isMobType whether an entity type id names a mob type (the game's registry decides) */
	static void check(String type, int baseCount, Predicate<String> isMobType) throws DungeonException {
		if (!isMobType.test(type)) {
			throw new DungeonException(type + " is not a mob type");
		}
		if (baseCount < 1) {
			throw new DungeonException("Count must be at least 1");
		}
	}

	/** The one closest to {@code where}, in the same dimension. */
	static Optional<SpawnPoint> nearest(List<SpawnPoint> points, Point where) {
		return points.stream().filter(p -> p.position().dimension().equals(where.dimension()))
				.min(Comparator.comparingDouble(p -> distanceSquared(p.position(), where)));
	}

	private static double distanceSquared(Point a, Point b) {
		double dx = a.x() - b.x();
		double dy = a.y() - b.y();
		double dz = a.z() - b.z();
		return dx * dx + dy * dy + dz * dz;
	}
}
