package se.metacraft.winter_dungeons.core.rails;

import se.metacraft.winter_dungeons.core.dungeon.Difficulty;

import java.util.Map;

/**
 * {@code rooms.rails} in {@code config/dungeons.json} (SPEC.md section 16, Room 1).
 *
 * @param fuel          per Difficulty: a leg's fuel as a multiple of its shortest way
 * @param rails         all rails as a multiple of the whole shortest way
 * @param cartSpeed     blocks per second
 * @param returnSeconds how long the cart stands without fuel before it returns to its last station
 * @param chestSpacing  the least distance between two chests
 */
public record RailsConfig(Map<Difficulty, Double> fuel, double rails, double cartSpeed, int returnSeconds,
		double chestSpacing) {

	public RailsConfig {
		fuel = Map.copyOf(fuel);
	}

	public static RailsConfig defaults() {
		return new RailsConfig(Map.of(Difficulty.EASY, 1.08, Difficulty.NORMAL, 1.04, Difficulty.HARD, 1.0), 1.3, 3, 5, 8);
	}

	public double fuel(Difficulty difficulty) {
		return fuel.get(difficulty);
	}
}
