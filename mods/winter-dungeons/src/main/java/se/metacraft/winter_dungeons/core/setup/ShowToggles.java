package se.metacraft.winter_dungeons.core.setup;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Which admins have {@code /dungeon <name> show} on for which Dungeons (SPEC.md section 8).
 * Dungeon names match ignoring case. Not saved: logging out (or a restart) turns it all off.
 */
public final class ShowToggles {
	/** Admin → (lower-case key → Dungeon name as given), in the order they were turned on. */
	private final Map<UUID, Map<String, String>> shown = new LinkedHashMap<>();

	/** Flips {@code show} for this admin and Dungeon; returns whether it is now on. */
	public boolean toggle(UUID admin, String dungeon) {
		Map<String, String> names = shown.computeIfAbsent(admin, a -> new LinkedHashMap<>());
		String key = key(dungeon);
		boolean nowOn = names.remove(key) == null;
		if (nowOn) {
			names.put(key, dungeon);
		} else if (names.isEmpty()) {
			shown.remove(admin);
		}
		return nowOn;
	}

	public List<String> shownTo(UUID admin) {
		return List.copyOf(shown.getOrDefault(admin, Map.of()).values());
	}

	/** Admins with at least one Dungeon shown. */
	public Set<UUID> admins() {
		return Set.copyOf(shown.keySet());
	}

	/** The admin logged out. */
	public void forget(UUID admin) {
		shown.remove(admin);
	}

	public void dungeonDeleted(String dungeon) {
		String key = key(dungeon);
		shown.values().forEach(names -> names.remove(key));
		shown.values().removeIf(Map::isEmpty);
	}

	private static String key(String name) {
		return name.toLowerCase(Locale.ROOT);
	}
}
