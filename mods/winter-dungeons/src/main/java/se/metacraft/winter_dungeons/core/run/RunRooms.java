package se.metacraft.winter_dungeons.core.run;

import se.metacraft.winter_dungeons.core.bridge.BridgeSettings;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.maze.PreparedMaze;
import se.metacraft.winter_dungeons.core.room.PlacedVariant;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomSettings;
import se.metacraft.winter_dungeons.core.room.VariantMarkers;
import se.metacraft.winter_dungeons.core.village.VillagePlan;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The Rooms of one Run (SPEC.md section 16): which there are, which are cleared and what the current one asks for.
 * The setup is copied at Run start, so changes only affect the next Run. Not saved: Runs are never resumed.
 */
public final class RunRooms {
	private final Map<Room, RoomSettings> rooms = new EnumMap<>(Room.class);
	private final Set<Room> cleared = EnumSet.noneOf(Room.class);
	private final Map<Room, String> objectives = new EnumMap<>(Room.class);

	private final Map<Room, PlacedVariant> variants = new EnumMap<>(Room.class);

	private PreparedMaze maze;
	private List<VillagePlan.Placed> village = List.of();

	private RunRooms() {
	}

	/** The Dungeon's Rooms; one that isn't completely set up is left out. */
	public static RunRooms of(Dungeon dungeon) {
		RunRooms run = new RunRooms();
		for (Room room : dungeon.rooms()) {
			if (dungeon.room(room).isComplete(room)) {
				run.rooms.put(room, dungeon.room(room));
			}
		}
		return run;
	}

	/** In play order. */
	public List<Room> all() {
		return List.copyOf(rooms.keySet());
	}

	public boolean has(Room room) {
		return rooms.containsKey(room);
	}

	public boolean isCleared(Room room) {
		return cleared.contains(room);
	}

	/** The first Room that isn't cleared; empty once only the Boss is left (or if there are no Rooms). */
	public Optional<Room> current() {
		return rooms.keySet().stream().filter(room -> !cleared.contains(room)).findFirst();
	}

	/** The Variant this Run's Room has, with its markers where they are in the world; empty without Variants. */
	public Optional<PlacedVariant> variant(Room room) {
		return Optional.ofNullable(variants.get(room));
	}

	/** The markers of all of this Run's Variants, where they are in the world. */
	public List<VariantMarkers> variantMarkers() {
		return variants.values().stream().map(PlacedVariant::markers).toList();
	}

	/** Run start: the Variant that was prepared. */
	public void setVariant(Room room, PlacedVariant variant) {
		variants.put(room, variant);
	}

	/** What only Room 2 has; empty if this Run doesn't have it. */
	public Optional<BridgeSettings> bridge() {
		return Optional.ofNullable(rooms.get(Room.BRIDGE)).map(RoomSettings::bridge);
	}

	/** The village of this Run's Room 1, as it stands; empty without one. */
	public List<VillagePlan.Placed> village() {
		return village;
	}

	/** Run start: the village that was built. */
	public void setVillage(List<VillagePlan.Placed> village) {
		this.village = List.copyOf(village);
	}

	/** The maze of this Run; empty if it has none. */
	public Optional<PreparedMaze> maze() {
		return Optional.ofNullable(maze);
	}

	/** Run start: the maze that was prepared. */
	public void setMaze(PreparedMaze maze) {
		this.maze = maze;
	}

	/** Everything that was built for this Run: it mustn't be overwritten. */
	public List<BlockBox> built() {
		List<BlockBox> built = new ArrayList<>(variants.values().stream().map(PlacedVariant::slot).toList());
		maze().map(m -> m.plan().settings()).ifPresent(settings -> built.addAll(settings.areas()));
		return built;
	}

	/** The Room's Gate; empty if this Run doesn't have the Room. */
	public Optional<BlockBox> gate(Room room) {
		return Optional.ofNullable(rooms.get(room)).map(RoomSettings::gate);
	}

	/** Where leaving the Room's course sends a Participant, and where Run items return to. */
	public Optional<Point> checkpoint(Room room) {
		return Optional.ofNullable(rooms.get(room)).map(RoomSettings::checkpoint);
	}

	/**
	 * The Room's objective is done. It stays cleared for the rest of the Run.
	 *
	 * @return the Gate to open, empty if the Room was cleared before or isn't part of this Run
	 */
	public Optional<BlockBox> clear(Room room) {
		if (!rooms.containsKey(room) || !cleared.add(room)) {
			return Optional.empty();
		}
		return Optional.of(rooms.get(room).gate());
	}

	/** What the Room asks for now, e.g. {@code Ornaments 3/9}. Shown while it is the current Room. */
	public void setObjective(Room room, String text) {
		objectives.put(room, text);
	}

	/** {@code Ornaments 3/9} while the maze is the current Room (user, 2026-12-11: only that in the action bar). */
	public Optional<String> ornaments() {
		return current().filter(room -> room == Room.MAZE).map(room -> objectives.getOrDefault(room, room.objective()));
	}

	/** {@code Maze: Find the ornaments} for the current Room. */
	public Optional<String> objective() {
		return current().map(room -> room.displayName() + ": " + objectives.getOrDefault(room, room.objective()));
	}
}
