package se.metacraft.winter_dungeons.mc.room;

/** How much preparation work may be done in one server tick, whatever is being prepared (SPEC.md section 16). */
public final class WorkBudget {
	/** Of a tick's 50 ms. */
	private static final long NANOS = 4_000_000;
	/** Changed blocks also cost afterwards (light, packets to players nearby). */
	private static final int CHANGES = 4096;

	private final long end = System.nanoTime() + NANOS;
	private int changes = CHANGES;

	boolean isSpent() {
		return changes <= 0 || System.nanoTime() >= end;
	}

	void changedBlock() {
		changes--;
	}
}
