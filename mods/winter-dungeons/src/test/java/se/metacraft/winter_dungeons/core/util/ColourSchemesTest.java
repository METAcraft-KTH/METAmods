package se.metacraft.winter_dungeons.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ColourSchemesTest {
	private static final ColourScheme GOLD_GREY_WHITE = new ColourScheme("gold", "gray", "white");
	private static final ColourScheme WINTER = new ColourScheme("aqua", "dark_aqua", "white");

	@Test
	void shippedSchemesAreDefaultWinterAndChristmas() {
		ColourSchemes schemes = ColourSchemes.shipped();

		assertEquals(GOLD_GREY_WHITE, schemes.of("default"));
		assertEquals(WINTER, schemes.of("winter"));
		assertEquals(java.util.List.of("default", "winter", "christmas"), schemes.names());
	}

	@Test
	void lookupIgnoresCase() {
		assertEquals(WINTER, ColourSchemes.shipped().of("Winter"));
	}

	@Test
	void unknownSchemeFallsBackToDefault() {
		assertEquals(GOLD_GREY_WHITE, ColourSchemes.shipped().of("lava"));
		assertEquals(GOLD_GREY_WHITE, ColourSchemes.shipped().of(null));
	}

	@Test
	void knowsWhichSchemesExist() {
		assertTrue(ColourSchemes.shipped().has("WINTER"));
		assertFalse(ColourSchemes.shipped().has("lava"));
	}
}
