package se.metacraft.winter_dungeons.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ThrottleTest {
	@Test
	void eachThingHappensOnlyEverySoOften() {
		Throttle<String> throttle = new Throttle<>(20);

		assertTrue(throttle.allows("a", 5));
		assertFalse(throttle.allows("a", 24));
		assertTrue(throttle.allows("b", 24));
		assertTrue(throttle.allows("a", 25));
		assertFalse(throttle.allows("a", 44));
	}
}
