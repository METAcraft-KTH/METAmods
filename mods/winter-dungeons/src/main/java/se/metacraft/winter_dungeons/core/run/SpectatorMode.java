package se.metacraft.winter_dungeons.core.run;

import java.util.Locale;
import java.util.Optional;

/**
 * How a fallen Participant spectates (SPEC.md section 4, Falling), set by {@code spectatorMode} in
 * {@code config/dungeons.json}. The lock is the default; the fallback (free camera kept
 * near the target) stays selectable as an alternative.
 */
public enum SpectatorMode {
	/** Camera attached to the target. */
	LOCK,
	/** Free spectator camera, pulled back to the target when more than 8 blocks away. */
	FALLBACK;

	public static final double FALLBACK_RADIUS = 8.0;

	public String configKey() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static Optional<SpectatorMode> fromConfigKey(String key) {
		for (SpectatorMode mode : values()) {
			if (mode.configKey().equals(key)) {
				return Optional.of(mode);
			}
		}
		return Optional.empty();
	}
}
