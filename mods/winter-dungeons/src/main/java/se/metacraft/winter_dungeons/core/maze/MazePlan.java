package se.metacraft.winter_dungeons.core.maze;

import se.metacraft.winter_dungeons.core.geometry.BlockBox;

/**
 * What the next Run's maze is put together from: equal while nothing changes that would make another maze.
 *
 * @param settings complete
 * @param gate     the blocks that open in the exit's door
 */
public record MazePlan(long seed, MazeSettings settings, BlockBox gate, double loops) {
	public MazeLayout layout() {
		return MazeLayout.generate(settings.geometry().orElseThrow(), settings.starter(), settings.exit(), loops, seed);
	}
}
