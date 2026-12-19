package se.metacraft.winter_dungeons.core.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NameGradientTest {
	private static final NameGradient RED_TO_BLUE = NameGradient.of(List.of("#FF0000", "#0000FF"));
	private static final NameGradient CHRISTMAS = NameGradient.of(List.of("#E3262E", "#F5C542", "#2E9E44"));

	@Test
	void firstLetterTakesTheFirstColourAndLastLetterTheLast() {
		assertEquals(List.of(0xFF0000, 0x0000FF), RED_TO_BLUE.colours("AB"));
	}

	@Test
	void lettersInBetweenAreBlendedEvenly() {
		assertEquals(List.of(0xFF0000, 0x800080, 0x0000FF), RED_TO_BLUE.colours("ABC"));
	}

	@Test
	void aOneLetterNameTakesTheFirstColour() {
		assertEquals(List.of(0xFF0000), RED_TO_BLUE.colours("A"));
	}

	@Test
	void anEmptyNameHasNoColours() {
		assertEquals(List.of(), RED_TO_BLUE.colours(""));
	}

	@Test
	void spacesDontUseUpAStep() {
		assertEquals(List.of(0xFF0000, 0xFF0000, 0x0000FF), RED_TO_BLUE.colours("A B"));
	}

	@Test
	void aLeadingSpaceTakesTheFirstColour() {
		assertEquals(List.of(0xFF0000, 0xFF0000), RED_TO_BLUE.colours(" A"));
	}

	@Test
	void multipleStopsAreWalkedInOrder() {
		assertEquals(List.of(0xE3262E, 0xEC7638, 0xF5C542, 0x92B243, 0x2E9E44), CHRISTMAS.colours("ABCDE"));
	}

	@Test
	void twoLettersOverThreeStopsSkipTheMiddle() {
		assertEquals(List.of(0xE3262E, 0x2E9E44), CHRISTMAS.colours("Ho"));
	}

	@Test
	void oneColourPerCodePoint() {
		assertEquals(2, RED_TO_BLUE.colours("❄A").size());
	}

	@Test
	void hexStopsAreValidatedWithAReason() {
		assertEquals("a name gradient needs at least 2 colours",
				assertThrows(IllegalArgumentException.class, () -> NameGradient.of(List.of("#FF0000"))).getMessage());
		assertEquals("gradient colour \"gold\" is not #RRGGBB",
				assertThrows(IllegalArgumentException.class,
						() -> NameGradient.of(List.of("#FF0000", "gold"))).getMessage());
	}
}
