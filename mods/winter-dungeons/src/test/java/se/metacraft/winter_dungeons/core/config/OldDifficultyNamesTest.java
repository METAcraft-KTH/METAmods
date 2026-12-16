package se.metacraft.winter_dungeons.core.config;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;

import static org.junit.jupiter.api.Assertions.*;

class OldDifficultyNamesTest {
	@Test
	void savedMediumIsNormal() {
		assertEquals(Difficulty.NORMAL, Difficulty.fromSavedKey("medium"));
		assertEquals(Difficulty.EASY, Difficulty.fromSavedKey("easy"));
	}
}
