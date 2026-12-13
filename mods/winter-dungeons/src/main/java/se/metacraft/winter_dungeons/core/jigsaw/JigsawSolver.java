package se.metacraft.winter_dungeons.core.jigsaw;

/**
 * The fewest swaps of side-by-side tiles that solve a jigsaw (for the Run's rank, user 2026-12-12). An exact search
 * (IDA*) with {@link JigsawBoard#distance} as the lower bound: every swap moves two tiles one step each, so it takes the
 * summed way home down by at most 2. The boards the Dungeon shuffles (distance up to 26 on a 4×4, 32 on a 5×5) solve in
 * mostly well under a second, but some 4×4s take a few seconds and 5×5s ten or more, so the Minecraft layer solves them
 * off the server thread. Should a search ever run past {@link #NODE_BUDGET}, the best lower bound found so far is used.
 */
public final class JigsawSolver {
	/** Search steps before giving up on the exact answer. */
	static final long NODE_BUDGET = 30_000_000L;

	private final int size;
	private final int[] tiles;
	/** Pairs of side-by-side cells. */
	private final int[][] edges;
	/** A random number per tile per cell; a board's key is those of its tiles XORed (Zobrist hashing). */
	private final long[][] keys;
	/**
	 * Boards met in this round of the search, with the fewest swaps they were reached in: an open-addressing table of
	 * {@link #TABLE} keys (about 18 MB while solving), filled to {@link #MOST_SEEN} at most.
	 */
	private final long[] seenKeys = new long[TABLE];
	private final byte[] seenDone = new byte[TABLE];
	private int seenCount;
	private long nodes;

	private JigsawSolver(JigsawBoard board) {
		size = board.size();
		tiles = new int[size * size];
		for (int cell = 0; cell < tiles.length; cell++) {
			tiles[cell] = board.tile(cell);
		}
		int[][] all = new int[2 * size * (size - 1)][];
		int n = 0;
		for (int cell = 0; cell < tiles.length; cell++) {
			if (cell % size < size - 1) {
				all[n++] = new int[] {cell, cell + 1};
			}
			if (cell / size < size - 1) {
				all[n++] = new int[] {cell, cell + size};
			}
		}
		edges = all;
		java.util.SplittableRandom random = new java.util.SplittableRandom(size);
		keys = new long[tiles.length][tiles.length];
		for (long[] row : keys) {
			for (int i = 0; i < row.length; i++) {
				row[i] = random.nextLong();
			}
		}
	}

	private static final int TABLE = 1 << 21;
	/** Most boards remembered per round; past this the search goes on without remembering more. */
	private static final int MOST_SEEN = TABLE / 10 * 7;

	/** The fewest swaps that solve the board (0 if it is solved). */
	public static int fewestSwaps(JigsawBoard board) {
		return new JigsawSolver(board).solve();
	}

	private int solve() {
		int sum = 0;
		for (int cell = 0; cell < tiles.length; cell++) {
			sum += steps(cell, tiles[cell]);
		}
		int bound = (sum + 1) / 2;
		long key = 0;
		for (int cell = 0; cell < tiles.length; cell++) {
			key ^= keys[cell][tiles[cell]];
		}
		while (true) {
			java.util.Arrays.fill(seenDone, (byte) -1);
			seenCount = 0;
			int next = search(0, bound, sum, -1, key);
			if (next == FOUND) {
				return bound;
			}
			if (nodes > NODE_BUDGET) {
				return bound;
			}
			bound = next;
		}
	}

	private static final int FOUND = -1;

	/** @return {@link #FOUND}, or the smallest cost over the bound seen */
	private int search(int done, int bound, int sum, int lastEdge, long key) {
		if (sum == 0) {
			return FOUND;
		}
		if (++nodes > NODE_BUDGET) {
			return Integer.MAX_VALUE;
		}
		if (!remember(key, done)) {
			return Integer.MAX_VALUE;
		}
		int least = Integer.MAX_VALUE;
		for (int e = 0; e < edges.length; e++) {
			if (e == lastEdge || lastEdge >= 0 && e < lastEdge && apart(e, lastEdge)) {
				// Undoing the last swap gains nothing; two swaps that share no cell are only tried in one order.
				continue;
			}
			int a = edges[e][0];
			int b = edges[e][1];
			int x = tiles[a];
			int y = tiles[b];
			int change = steps(b, x) - steps(a, x) + steps(a, y) - steps(b, y);
			int after = sum + change;
			int cost = done + 1 + (after + 1) / 2;
			if (cost > bound) {
				least = Math.min(least, cost);
				continue;
			}
			tiles[a] = y;
			tiles[b] = x;
			int found = search(done + 1, bound, after, e,
					key ^ keys[a][x] ^ keys[b][y] ^ keys[a][y] ^ keys[b][x]);
			tiles[a] = x;
			tiles[b] = y;
			if (found == FOUND) {
				return FOUND;
			}
			least = Math.min(least, found);
		}
		return least;
	}

	/** Notes the board as reached in {@code done} swaps; {@code false} if it was reached in as few before. */
	private boolean remember(long key, int done) {
		int slot = (int) (key ^ key >>> 32) & TABLE - 1;
		while (seenDone[slot] >= 0) {
			if (seenKeys[slot] == key) {
				if (seenDone[slot] <= done) {
					return false;
				}
				seenDone[slot] = (byte) done;
				return true;
			}
			slot = slot + 1 & TABLE - 1;
		}
		if (seenCount < MOST_SEEN) {
			seenKeys[slot] = key;
			seenDone[slot] = (byte) done;
			seenCount++;
		}
		return true;
	}

	private boolean apart(int e, int f) {
		int[] one = edges[e];
		int[] two = edges[f];
		return one[0] != two[0] && one[0] != two[1] && one[1] != two[0] && one[1] != two[1];
	}

	private int steps(int a, int b) {
		return Math.abs(a / size - b / size) + Math.abs(a % size - b % size);
	}
}
