package se.metacraft.winter_dungeons.core.sound;

import se.metacraft.winter_dungeons.core.util.Clock;

import java.util.Optional;

/**
 * Run timer sounds for Participants (SPEC.md section 13): a bell once at 1 minute left and a tick at each of
 * the last 10 seconds. Ask once per server tick: the remaining time goes down by exactly one tick each time,
 * so each mark is hit once. A Run shorter than a minute never rings the bell.
 */
public final class RunTimerSounds {
	private static final long ONE_MINUTE = Clock.ticks(60);
	private static final long LAST_SECONDS = Clock.ticks(10);

	private RunTimerSounds() {
	}

	/** The sound for this tick of a Run with this many ticks left, if any. */
	public static Optional<SoundCue> at(long remainingTicks) {
		if (remainingTicks == ONE_MINUTE) {
			return Optional.of(SoundCue.of(SoundMoment.ONE_MINUTE_LEFT));
		}
		if (remainingTicks > 0 && remainingTicks <= LAST_SECONDS && remainingTicks % Clock.TICKS_PER_SECOND == 0) {
			return Optional.of(SoundCue.of(SoundMoment.LAST_TEN_SECONDS));
		}
		return Optional.empty();
	}
}
