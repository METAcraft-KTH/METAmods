package se.metacraft.winter_dungeons.core.maze;

import se.metacraft.winter_dungeons.core.geometry.Side;

/**
 * A cell at the grid's edge, with the side that faces out: where the globe joins the maze, or where its exit is.
 *
 * @param index along that side, from 0 (west or north)
 */
public record MazeEdge(Side side, int index) {
	/** The cell, as column and row of the grid. */
	public MazeLayout.At cell(int cells) {
		return switch (side) {
			case NORTH -> new MazeLayout.At(index, 0);
			case SOUTH -> new MazeLayout.At(index, cells - 1);
			case WEST -> new MazeLayout.At(0, index);
			case EAST -> new MazeLayout.At(cells - 1, index);
		};
	}

	/** In Dungeon files and messages, e.g. {@code north 3}. */
	public String text() {
		return side.key() + " " + index;
	}
}
