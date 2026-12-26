package se.metacraft.winter_dungeons.core.sound;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A vanilla sound to play: its id (e.g. {@code minecraft:block.bell.use}), volume and pitch.
 */
public record Sound(String id, double volume, double pitch) {
	private static final double HEARING_RANGE = 16;
	private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

	/** From how far it is heard where its position matters, in blocks (as in vanilla). */
	public double range() {
		return HEARING_RANGE * Math.max(1, volume);
	}

	/** The same sound with its pitch multiplied by a factor. */
	public Sound pitchedBy(double factor) {
		return new Sound(id, volume, pitch * factor);
	}

	/**
	 * A sound id with the {@code minecraft:} namespace added if it has none, or empty if it can't be a sound id.
	 */
	public static Optional<String> normalisedId(String text) {
		String id = text.indexOf(':') < 0 ? "minecraft:" + text : text;
		return ID.matcher(id).matches() ? Optional.of(id.toLowerCase(Locale.ROOT)) : Optional.empty();
	}
}
