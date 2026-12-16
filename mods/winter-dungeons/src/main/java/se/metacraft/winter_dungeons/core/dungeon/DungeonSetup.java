package se.metacraft.winter_dungeons.core.dungeon;

import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomSettings;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Everything about a {@link Dungeon} that is saved ({@link Dungeon#setup}, {@link Dungeon#restore}). Unset parts are
 * {@code null}.
 *
 * @param scheme      kept as saved, even if the config no longer has it (it then shows in the default colours)
 * @param displayName empty when players see the name
 * @param rooms       only those with at least one part set
 */
public record DungeonSetup(String name, boolean open, int baseTimeMinutes, OptionalInt maxPlayers, String scheme,
		Optional<String> displayName, BlockLocation queuePos1, BlockLocation queuePos2, Point start, Point exit,
		BlockLocation board, List<Trigger> triggers, List<SpawnPoint> spawnPoints, BossPoint boss,
		Map<Room, RoomSettings> rooms) {
}
