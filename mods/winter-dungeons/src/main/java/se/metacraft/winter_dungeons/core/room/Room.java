package se.metacraft.winter_dungeons.core.room;

import se.metacraft.winter_dungeons.core.run.RunRooms;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** The stages of a Run before the Boss, in the order they are played (SPEC.md section 16). Each is optional per Dungeon. */
public enum Room {
	RAILS("Rails", "Bring the cart to the gate in the ice wall"),
	BRIDGE("Bridge", "Defeat the Evil Snowmen"),
	MAZE("Maze", "Find the ornaments");

	private final String displayName;
	private final String objective;

	Room(String displayName, String objective) {
		this.displayName = displayName;
		this.objective = objective;
	}

	/** As admins and players see it. */
	public String displayName() {
		return displayName;
	}

	/** What the action bar says until the Room's gameplay says something else ({@link RunRooms#setObjective}). */
	public String objective() {
		return objective;
	}

	/** 1 for the first Room. */
	public int number() {
		return ordinal() + 1;
	}

	/** In commands, Dungeon files and item tags, e.g. {@code rails}. */
	public String key() {
		return name().toLowerCase(Locale.ROOT);
	}

	/** What a Variant with these markers still needs to be usable: no Room asks for markers on its Variants. */
	public List<String> missingMarkers(VariantMarkers markers) {
		return List.of();
	}

	public static Optional<Room> fromKey(String key) {
		for (Room room : values()) {
			if (room.key().equals(key)) {
				return Optional.of(room);
			}
		}
		return Optional.empty();
	}
}
