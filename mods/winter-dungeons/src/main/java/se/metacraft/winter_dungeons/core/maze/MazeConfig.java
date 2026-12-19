package se.metacraft.winter_dungeons.core.maze;

import se.metacraft.winter_dungeons.core.dungeon.Difficulty;

import java.util.EnumMap;
import java.util.Map;

/**
 * {@code rooms.maze} in {@code config/dungeons.json} (SPEC.md section 16, Room 4). Distances are in blocks.
 *
 * @param difficulties    how each Difficulty makes the maze harder
 * @param ornamentSpacing the least distance between two ornaments, while there is room
 * @param mobSpacing      the same between two places where mobs appear
 * @param mobStarterWalk  the least way from the starter room to such a place
 * @param mobRange        a mob appears when a living Participant is this close
 * @param mobHidden       but nobody is this close
 * @param roomMobs        mobs in each room of the maze, before scaling, besides the Dungeon's mob count elsewhere
 */
public record MazeConfig(Map<Difficulty, MazeDifficulty> difficulties, double ornamentSpacing, double mobSpacing,
		double mobStarterWalk, double mobRange, double mobHidden, int roomMobs) {
	public static final int MOST_ROOM_MOBS = 9;

	public MazeConfig {
		difficulties = Map.copyOf(difficulties);
	}

	public static MazeConfig defaults() {
		return new MazeConfig(defaultDifficulties(), 20, 10, 16, 24, 8, 3);
	}

	/** Easy is the maze as it was; harder ones close the loops and send the ornaments farther. */
	public static Map<Difficulty, MazeDifficulty> defaultDifficulties() {
		Map<Difficulty, MazeDifficulty> table = new EnumMap<>(Difficulty.class);
		table.put(Difficulty.EASY, new MazeDifficulty(0.08, 0.75, 0));
		table.put(Difficulty.NORMAL, new MazeDifficulty(0.04, 0.9, 1));
		table.put(Difficulty.HARD, new MazeDifficulty(0, 1, 2));
		return table;
	}

	public MazeDifficulty difficulty(Difficulty difficulty) {
		return difficulties.get(difficulty);
	}
}
