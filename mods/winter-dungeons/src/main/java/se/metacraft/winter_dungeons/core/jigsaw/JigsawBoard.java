package se.metacraft.winter_dungeons.core.jigsaw;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * One picture of the Bridge's phase 2 (SPEC.md section 16): which tile lies where. Cells and tiles are
 * counted row by row from the top left; tile n belongs on cell n. Two tiles directly beside each other can be swapped,
 * so every arrangement can be solved.
 */
public final class JigsawBoard {
	private final int size;
	private final int[] tiles;

	private JigsawBoard(int size) {
		this.size = size;
		this.tiles = new int[size * size];
		for (int cell = 0; cell < tiles.length; cell++) {
			tiles[cell] = cell;
		}
	}

	/** @param size tiles per side */
	public static JigsawBoard solved(int size) {
		return new JigsawBoard(size);
	}

	/**
	 * Random swaps until the board is this far from solved; a swap changes the distance by at most one, so it is met
	 * exactly.
	 *
	 * @param distance 1 to {@link #mostDistance}
	 */
	public static JigsawBoard shuffled(int size, int distance, RandomGenerator random) {
		if (distance < 1 || distance > mostDistance(size)) {
			throw new IllegalArgumentException("A " + size + "x" + size + " jigsaw can't be shuffled to distance " + distance);
		}
		JigsawBoard board = new JigsawBoard(size);
		while (board.distance() != distance) {
			int cell = random.nextInt(size * size);
			int other = cell + (random.nextBoolean() ? 1 : size);
			if (board.areAdjacent(cell, other)) {
				board.swap(cell, other);
			}
		}
		return board;
	}

	/** Beyond this random swaps hardly ever get a board (24 for 4×4, 46 for 5×5). */
	public static int mostDistance(int size) {
		return size * size * size * 3 / 8;
	}

	public int size() {
		return size;
	}

	/** Another board with the tiles where they lie now. */
	public JigsawBoard copy() {
		JigsawBoard copy = new JigsawBoard(size);
		System.arraycopy(tiles, 0, copy.tiles, 0, tiles.length);
		return copy;
	}

	/** The tile lying on a cell. */
	public int tile(int cell) {
		return tiles[cell];
	}

	/** The tiles in the order of their cells. */
	public List<Integer> tiles() {
		List<Integer> all = new ArrayList<>();
		for (int tile : tiles) {
			all.add(tile);
		}
		return List.copyOf(all);
	}

	/** Whether two cells lie directly beside each other: left, right, up or down, not diagonally. */
	public boolean areAdjacent(int a, int b) {
		return a >= 0 && b >= 0 && a < tiles.length && b < tiles.length && steps(a, b) == 1;
	}

	/** @throws IllegalArgumentException if the cells aren't adjacent */
	public void swap(int a, int b) {
		if (!areAdjacent(a, b)) {
			throw new IllegalArgumentException("Cells " + a + " and " + b + " aren't adjacent");
		}
		int tile = tiles[a];
		tiles[a] = tiles[b];
		tiles[b] = tile;
	}

	public boolean isSolved() {
		return distance() == 0;
	}

	/** Half the sum of all tiles' ways home, rounded up. */
	public int distance() {
		int sum = 0;
		for (int cell = 0; cell < tiles.length; cell++) {
			sum += steps(cell, tiles[cell]);
		}
		return (sum + 1) / 2;
	}

	private int steps(int a, int b) {
		return Math.abs(a / size - b / size) + Math.abs(a % size - b % size);
	}
}
