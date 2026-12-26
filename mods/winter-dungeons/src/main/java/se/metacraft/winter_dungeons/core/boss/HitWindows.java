package se.metacraft.winter_dungeons.core.boss;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Minecraft's pause between two hits, but for each attacker on their own. Vanilla has one for the victim, so of
 * several players hitting at once only one would count.
 */
public final class HitWindows {
	/** As long as vanilla's. */
	static final int TICKS = 10;

	private record Hit(long tick, float amount) {
	}

	private final Map<UUID, Hit> last = new HashMap<>();

	/** How much of this hit counts: all of it, or within the pause only what exceeds the attacker's last hit. */
	public float admit(UUID attacker, float amount, long tick) {
		Hit before = last.get(attacker);
		if (before == null || tick - before.tick() >= TICKS) {
			last.put(attacker, new Hit(tick, amount));
			return amount;
		}
		if (amount <= before.amount()) {
			return 0;
		}
		last.put(attacker, new Hit(before.tick(), amount));
		return amount - before.amount();
	}
}
