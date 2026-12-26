package se.metacraft.winter_dungeons.core.rails;

import java.util.ArrayList;
import java.util.List;

/** How much fuel and how many rails a Rails Variant's ways need (SPEC.md section 16). */
public final class RailsPlan {
	/** Keeps a product such as 1.15 × 60 from being rounded up past its exact value. */
	private static final double ROUNDING = 1e-6;

	private RailsPlan() {
	}

	/**
	 * What each stop loads, for the way to the next one.
	 *
	 * @param ways   the shortest way of each leg
	 * @param factor of the difficulty
	 */
	public static List<Integer> fuel(List<Integer> ways, double factor) {
		return ways.stream().map(way -> roundUp(way * factor)).toList();
	}

	/** How many stops nearer the gate each stop's fuel reaches, at least: the party's choice of ways. */
	public static final int CHOICES = 2;

	/**
	 * Fuel and rails when the party picks its own way from stop to stop (user, 2026-12-11: more fuel stations, "more
	 * options for different rail paths").
	 *
	 * @param fuel  what the start and each station load (all stops but the gate end)
	 * @param rails all rails of the Run
	 */
	public record Routes(List<Integer> fuel, int rails, boolean reachesGate) {
	}

	/**
	 * Each stop loads enough to get to any of its {@link #CHOICES} nearest stops that lie nearer the gate (the gate end
	 * included), so there is always a way on and a choice of ways. The rails are enough for halfway between the
	 * shortest way through and the longest one made of such choices.
	 *
	 * @param ways      the shortest way from stop to stop, {@code -1} where there is none; stop 0 is the cart start, the
	 *                  last the gate end
	 * @param fuelFactor of the difficulty
	 */
	public static Routes routes(int[][] ways, double fuelFactor, double railsFactor) {
		int n = ways.length;
		int gate = n - 1;
		List<Integer> fuel = new ArrayList<>();
		List<List<Integer>> choices = new ArrayList<>();
		for (int i = 0; i < gate; i++) {
			int toGate = ways[i][gate];
			List<Integer> on = new ArrayList<>();
			for (int j = 0; j < n; j++) {
				int there = j == gate ? 0 : ways[j][gate];
				if (j != i && ways[i][j] >= 0 && toGate >= 0 && there >= 0 && there < toGate) {
					on.add(j);
				}
			}
			final int from = i;
			on.sort(java.util.Comparator.comparingInt(j -> ways[from][j]));
			List<Integer> picked = on.subList(0, Math.min(CHOICES, on.size()));
			choices.add(List.copyOf(picked));
			int reach = picked.stream().mapToInt(j -> ways[from][j]).max().orElse(1);
			fuel.add(roundUp(reach * fuelFactor));
		}
		// Shortest way through, going anywhere the fuel reaches (Dijkstra; few stops).
		long[] shortest = new long[n];
		java.util.Arrays.fill(shortest, Long.MAX_VALUE);
		shortest[0] = 0;
		boolean[] done = new boolean[n];
		for (int k = 0; k < n; k++) {
			int u = -1;
			for (int i = 0; i < n; i++) {
				if (!done[i] && shortest[i] != Long.MAX_VALUE && (u < 0 || shortest[i] < shortest[u])) {
					u = i;
				}
			}
			if (u < 0 || u == gate) {
				break;
			}
			done[u] = true;
			for (int v = 0; v < n; v++) {
				if (v != u && ways[u][v] >= 0 && ways[u][v] <= fuel.get(u)) {
					shortest[v] = Math.min(shortest[v], shortest[u] + ways[u][v]);
				}
			}
		}
		boolean reaches = shortest[gate] != Long.MAX_VALUE;
		// Longest way made of choices: they always lead nearer the gate, so there are no loops.
		long[] longest = new long[n];
		Integer[] order = new Integer[gate];
		for (int i = 0; i < gate; i++) {
			order[i] = i;
		}
		java.util.Arrays.sort(order, java.util.Comparator.comparingInt((Integer i) -> ways[i][gate]));
		for (int i : order) {
			for (int j : choices.get(i)) {
				longest[i] = Math.max(longest[i], ways[i][j] + (j == gate ? 0 : longest[j]));
			}
		}
		long through = reaches ? (shortest[gate] + Math.max(longest[0], shortest[gate])) / 2 : 1;
		return new Routes(fuel, Math.max(1, roundUp(through * railsFactor)), reaches);
	}

	/** All rails of a Run. */
	public static int rails(List<Integer> ways, double factor) {
		return roundUp(ways.stream().mapToInt(Integer::intValue).sum() * factor);
	}

	/** How many rails lie in each chest; fewer chests if there aren't enough rails. */
	public static List<Integer> share(int rails, int chests) {
		int used = Math.min(rails, chests);
		List<Integer> shares = new ArrayList<>();
		for (int i = 0; i < used; i++) {
			shares.add(rails / used + (i < rails % used ? 1 : 0));
		}
		return shares;
	}

	private static int roundUp(double value) {
		return (int) Math.ceil(value - ROUNDING);
	}
}
