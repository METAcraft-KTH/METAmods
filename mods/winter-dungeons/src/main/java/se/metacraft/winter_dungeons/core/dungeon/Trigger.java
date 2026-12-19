package se.metacraft.winter_dungeons.core.dungeon;

import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;

import java.util.Locale;

/**
 * A named box that fires once per Run when a living, online Participant first enters it (SPEC.md section 7).
 * Corners are {@code null} until set. The special Trigger {@link #START} has no box and is never stored.
 */
public record Trigger(String name, BlockLocation pos1, BlockLocation pos2) {
	public static final String START = "start";

	/** The box, or {@code null} unless both corners are set in the same dimension. */
	public BlockBox box() {
		return BlockBox.of(pos1, pos2);
	}

	public static boolean isStart(String name) {
		return START.equalsIgnoreCase(name);
	}

	/** Refuses names a Trigger with a box can't have. */
	static void checkBoxName(String name) throws DungeonException {
		if (isStart(name)) {
			throw new DungeonException("The start Trigger fires at Run start and has no box");
		}
		checkName(name);
	}

	/** Refuses names that can't be typed as a Trigger argument. */
	static void checkName(String name) throws DungeonException {
		if (!Dungeons.VALID_NAME.matcher(name).matches()) {
			throw new DungeonException("Trigger names may only use letters, digits, _ and - (max 32)");
		}
		if (key(name).equals("remove")) {
			throw new DungeonException("'remove' can't be a Trigger name");
		}
	}

	static String key(String name) {
		return name.toLowerCase(Locale.ROOT);
	}
}
