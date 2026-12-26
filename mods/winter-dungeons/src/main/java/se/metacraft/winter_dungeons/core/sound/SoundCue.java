package se.metacraft.winter_dungeons.core.sound;

import se.metacraft.winter_dungeons.core.dungeon.Difficulty;

/**
 * A sound to play now: which {@link SoundMoment}, and a factor on its configured pitch (1 = as configured).
 */
public record SoundCue(SoundMoment moment, double pitchFactor) {
	public static SoundCue of(SoundMoment moment) {
		return new SoundCue(moment, 1.0);
	}

	/**
	 * A difficulty-selected sound: higher for harder difficulties. Easy plays at the configured pitch, Normal a
	 * major third (4 semitones) and Hard a fifth (7 semitones) above it.
	 */
	public static SoundCue difficulty(SoundMoment moment, Difficulty difficulty) {
		int semitones = switch (difficulty) {
			case EASY -> 0;
			case NORMAL -> 4;
			case HARD -> 7;
		};
		return new SoundCue(moment, Math.pow(2, semitones / 12.0));
	}
}
