package se.metacraft.winter_dungeons.core.sound;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;

import static org.junit.jupiter.api.Assertions.*;

class SoundCueTest {
	@Test
	void difficultySelectedIsHigherForHarderDifficulties() {
		double normal = SoundCue.difficulty(SoundMoment.DIFFICULTY_CHIME, Difficulty.EASY).pitchFactor();
		double medium = SoundCue.difficulty(SoundMoment.DIFFICULTY_CHIME, Difficulty.NORMAL).pitchFactor();
		double hard = SoundCue.difficulty(SoundMoment.DIFFICULTY_CHIME, Difficulty.HARD).pitchFactor();

		assertEquals(1.0, normal, 1e-9);
		assertTrue(medium > normal);
		assertTrue(hard > medium);
	}

	@Test
	void difficultyStepsAreAMajorThirdAndAFifth() {
		assertEquals(Math.pow(2, 4 / 12.0), SoundCue.difficulty(SoundMoment.DIFFICULTY_CLICK, Difficulty.NORMAL).pitchFactor(), 1e-9);
		assertEquals(Math.pow(2, 7 / 12.0), SoundCue.difficulty(SoundMoment.DIFFICULTY_CLICK, Difficulty.HARD).pitchFactor(), 1e-9);
	}
}
