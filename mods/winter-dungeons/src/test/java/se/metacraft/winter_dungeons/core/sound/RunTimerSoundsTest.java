package se.metacraft.winter_dungeons.core.sound;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.util.Clock;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class RunTimerSoundsTest {
	/** Every cue over a whole Run of this many ticks, counting down one tick at a time to 1. */
	private static List<SoundCue> wholeRun(long timeLimitTicks) {
		List<SoundCue> cues = new ArrayList<>();
		for (long remaining = timeLimitTicks; remaining >= 1; remaining--) {
			RunTimerSounds.at(remaining).ifPresent(cues::add);
		}
		return cues;
	}

	@Test
	void oneMinuteBellRingsExactlyOnce() {
		List<SoundCue> cues = wholeRun(Clock.ticks(15 * 60));

		assertEquals(1, cues.stream().filter(c -> c.moment() == SoundMoment.ONE_MINUTE_LEFT).count());
		assertEquals(Optional.of(SoundCue.of(SoundMoment.ONE_MINUTE_LEFT)), RunTimerSounds.at(Clock.ticks(60)));
	}

	@Test
	void lastTenSecondsTickOncePerSecond() {
		List<SoundCue> ticks = wholeRun(Clock.ticks(15 * 60)).stream()
				.filter(c -> c.moment() == SoundMoment.LAST_TEN_SECONDS).toList();

		assertEquals(10, ticks.size());
		assertEquals(Optional.of(SoundCue.of(SoundMoment.LAST_TEN_SECONDS)), RunTimerSounds.at(Clock.ticks(10)));
		assertEquals(Optional.of(SoundCue.of(SoundMoment.LAST_TEN_SECONDS)), RunTimerSounds.at(Clock.ticks(1)));
	}

	@Test
	void nothingBetweenTheMarks() {
		assertEquals(Optional.empty(), RunTimerSounds.at(Clock.ticks(60) - 1));
		assertEquals(Optional.empty(), RunTimerSounds.at(Clock.ticks(11)));
		assertEquals(Optional.empty(), RunTimerSounds.at(Clock.ticks(10) + 5));
		assertEquals(Optional.empty(), RunTimerSounds.at(0));
	}

	@Test
	void aRunShorterThanAMinuteHasNoBellButStillTicks() {
		List<SoundCue> cues = wholeRun(Clock.ticks(42));

		assertTrue(cues.stream().noneMatch(c -> c.moment() == SoundMoment.ONE_MINUTE_LEFT));
		assertEquals(10, cues.size());
	}
}
