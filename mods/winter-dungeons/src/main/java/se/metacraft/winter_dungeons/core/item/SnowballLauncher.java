package se.metacraft.winter_dungeons.core.item;

import se.metacraft.winter_dungeons.core.util.Clock;

import java.util.Optional;

/**
 * The state of one snowball launcher (SPEC.md section 23), in game time. It fires single snowballs or bursts, reloads
 * when it is empty and slowly refills itself while it isn't fired.
 *
 * @param burst     snowballs still to come by themselves: the rest of a burst, or a queued click's
 * @param reloading empty and refilling all at once; it can't fire
 * @param nextAt    when it can fire again
 * @param refillAt  when the reload is done, or the next single snowball is refilled
 */
public record SnowballLauncher(int ammo, boolean rapid, int burst, boolean reloading, long nextAt, long refillAt) {
	public static final int MAX_AMMO = 16;
	public static final int BURST = 4;
	/** As long as the model's shoot animation. */
	public static final int SHOT_TICKS = 12;
	public static final int BURST_SHOT_TICKS = 6;
	public static final int RELOAD_TICKS = Clock.ticks(8);
	/** Unused for this long, it starts to refill. */
	public static final int IDLE_TICKS = Clock.ticks(3);
	public static final int REFILL_TICKS = Clock.ticks(1);
	/** A click this long before it can fire again isn't lost. Held, right-click repeats every 4 ticks. */
	static final int QUEUE_TICKS = 4;
	/** Holding right-click repeats it: the mode must not flip back and forth. */
	static final int SWITCH_TICKS = 8;

	public static final SnowballLauncher FULL = new SnowballLauncher(MAX_AMMO, false, 0, false, 0, 0);

	public enum Event {
		NONE, SHOT, RELOAD_STARTED, RELOADED
	}

	public record Step(SnowballLauncher launcher, Event event) {
	}

	/** Right-click: the launcher after its first snowball, or empty if it can't fire now. */
	public Optional<SnowballLauncher> pull(long now) {
		return now < nextAt || ammo == 0 || reloading || burst > 0 ? Optional.empty()
				: Optional.of(shot(now, rapid ? BURST - 1 : 0));
	}

	/** Right-click just before it can fire again: it then fires by itself. Empty if it is too early or can't. */
	public Optional<SnowballLauncher> queue(long now) {
		return now < nextAt - QUEUE_TICKS || ammo == 0 || reloading || burst > 0 ? Optional.empty()
				: Optional.of(new SnowballLauncher(ammo, rapid, rapid ? BURST : 1, false, nextAt, refillAt));
	}

	/** Sneak + right-click: the other mode, or empty if it was switched or fired just now. */
	public Optional<SnowballLauncher> switchMode(long now) {
		return now < nextAt || burst > 0 ? Optional.empty()
				: Optional.of(new SnowballLauncher(ammo, !rapid, 0, reloading, now + SWITCH_TICKS, refillAt));
	}

	/** Every tick. Out of the hand a burst stops, but it still refills. */
	public Step tick(long now, boolean held) {
		if (reloading) {
			return now < refillAt ? unchanged()
					: new Step(new SnowballLauncher(MAX_AMMO, rapid, 0, false, nextAt, 0), Event.RELOADED);
		}
		if (ammo == 0) {
			// After the last shot's animation.
			return now < nextAt ? unchanged()
					: new Step(new SnowballLauncher(0, rapid, 0, true, nextAt, now + RELOAD_TICKS), Event.RELOAD_STARTED);
		}
		if (burst > 0) {
			if (!held) {
				return new Step(new SnowballLauncher(ammo, rapid, 0, false, nextAt, refillAt), Event.NONE);
			}
			return now < nextAt ? unchanged() : new Step(shot(now, burst - 1), Event.SHOT);
		}
		if (ammo < MAX_AMMO && now >= refillAt) {
			return new Step(new SnowballLauncher(ammo + 1, rapid, 0, false, nextAt, now + REFILL_TICKS), Event.NONE);
		}
		return unchanged();
	}

	private SnowballLauncher shot(long now, int burstLeft) {
		int left = Math.min(burstLeft, ammo - 1);
		return new SnowballLauncher(ammo - 1, rapid, left, false, now + (left > 0 ? BURST_SHOT_TICKS : SHOT_TICKS),
				now + IDLE_TICKS);
	}

	private Step unchanged() {
		return new Step(this, Event.NONE);
	}
}
