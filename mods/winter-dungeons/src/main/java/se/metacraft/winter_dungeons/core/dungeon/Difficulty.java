package se.metacraft.winter_dungeons.core.dungeon;

import se.metacraft.winter_dungeons.core.config.ConfigFile;

import java.util.Locale;

/** The level chosen for a Run (SPEC.md sections 3 and 5). */
public enum Difficulty {
	EASY("Easy", 0.8),
	NORMAL("Normal", 1.0),
	HARD("Hard", 1.2);

	private final String displayName;
	private final double scoreMultiplier;

	Difficulty(String displayName, double scoreMultiplier) {
		this.displayName = displayName;
		this.scoreMultiplier = scoreMultiplier;
	}

	/** What the Run's score is multiplied by before the presents are added (user, 2026-12-12): -20%, 100%, +20%. */
	public double scoreMultiplier() {
		return scoreMultiplier;
	}

	public String displayName() {
		return displayName;
	}

	/** Key used in {@code config/dungeons.json}, e.g. {@code hard}. */
	public String configKey() {
		return name().toLowerCase(Locale.ROOT);
	}

	/**
	 * The difficulty a saved key names. Before 2026-12-12 the levels were Normal, Medium and Hard; a saved
	 * {@code medium} is now {@code normal} (files with the old names are renamed by {@link ConfigFile}).
	 */
	public static Difficulty fromSavedKey(String key) {
		String upper = key.toUpperCase(Locale.ROOT);
		return upper.equals("MEDIUM") ? NORMAL : valueOf(upper);
	}
}
