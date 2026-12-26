package se.metacraft.winter_dungeons.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClockTest {
	@Test
	void formatsTicksAsMinutesAndSecondsRoundingUp() {
		assertEquals("15:00", Clock.format(15 * 60 * 20));
		assertEquals("8:42", Clock.format((8 * 60 + 42) * 20));
		assertEquals("8:42", Clock.format((8 * 60 + 41) * 20 + 1));
		assertEquals("0:05", Clock.format(100));
		assertEquals("0:00", Clock.format(0));
		assertEquals("10:30", Clock.format(10 * 60 * 20 + 30 * 20));
	}

	@Test
	void secondsLeftRoundsUp() {
		assertEquals(30, Clock.secondsLeft(600));
		assertEquals(30, Clock.secondsLeft(581));
		assertEquals(29, Clock.secondsLeft(580));
		assertEquals(1, Clock.secondsLeft(1));
		assertEquals(0, Clock.secondsLeft(0));
	}
}
