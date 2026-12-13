package se.metacraft.winter_dungeons.mc;

/** How long work spread over ticks takes, for the log. */
final class StepTimer {
	private int steps;
	private long nanos;
	private long longest;

	void step(long start) {
		long took = System.nanoTime() - start;
		steps++;
		nanos += took;
		longest = Math.max(longest, took);
	}

	/** {@code 63 tick(s), 250 ms in all, at most 4.2 ms per tick}. */
	String summary() {
		return steps + " tick(s), " + nanos / 1_000_000 + " ms in all, at most " + Math.round(longest / 100_000.0) / 10.0
				+ " ms per tick";
	}
}
