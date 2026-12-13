package se.metacraft.winter_dungeons.core.util;

import java.util.HashMap;
import java.util.Map;

/** Lets the same thing happen only every so often. Not saved. */
public final class Throttle<K> {
	private final long ticks;
	private final Map<K, Long> last = new HashMap<>();

	/** @param ticks between one time and the next */
	public Throttle(long ticks) {
		this.ticks = ticks;
	}

	/** Whether it may happen now; if so, it counts as happening. */
	public boolean allows(K what, long now) {
		Long before = last.get(what);
		if (before != null && now - before < ticks) {
			return false;
		}
		last.put(what, now);
		return true;
	}
}
