package se.metacraft.winter_dungeons.core.setup;

import se.metacraft.winter_dungeons.core.dungeon.Dungeon;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Which ops have been told that an open Dungeon lets nobody in because a Room became incomplete (SPEC.md section 16).
 * Each is told once, also one who comes online later. Not saved.
 */
public final class IncompleteRooms {
	private final Map<String, Set<UUID>> told = new HashMap<>();

	/** Call regularly. Returns who is to be told now. */
	public Set<UUID> toTell(Dungeon dungeon, Collection<UUID> ops) {
		String key = dungeon.name().toLowerCase(Locale.ROOT);
		if (!isConcerned(dungeon)) {
			told.remove(key);
			return Set.of();
		}
		Set<UUID> now = new LinkedHashSet<>(ops);
		Set<UUID> before = told.computeIfAbsent(key, k -> new LinkedHashSet<>());
		now.removeAll(before);
		before.addAll(now);
		return now;
	}

	/** Whether it was set to be open but lets nobody in. */
	public static boolean isConcerned(Dungeon dungeon) {
		return dungeon.isOpen() && !dungeon.letsPlayersIn();
	}

	public static String notice(String dungeon, List<String> missing) {
		return dungeon + " is closed to players until it is complete again. Missing: " + String.join(", ", missing);
	}
}
