package se.metacraft.winter_dungeons.core.dungeon;

import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomSettings;
import se.metacraft.winter_dungeons.core.run.Runs;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** All Dungeons known to the server, by name. Names are unique ignoring case. */
public final class Dungeons {
	/** Sub-command words of {@code /dungeon} that can't be Dungeon names. */
	public static final Set<String> RESERVED_NAMES = Set.of("create", "delete", "list", "reload", "selector");
	/**
	 * Valid Dungeon and Trigger names. Dungeon names double as file names ({@code <world>/dungeons/<name>.json}),
	 * so keep them file-safe; Trigger names must be typeable as one command word.
	 */
	public static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9_-]{1,32}");

	private final Map<String, Dungeon> byKey = new TreeMap<>();

	public Dungeon create(String name) throws DungeonException {
		checkNameIsFree(name);
		Dungeon dungeon = new Dungeon(name);
		byKey.put(key(name), dungeon);
		return dungeon;
	}

	/** Adds a Dungeon read from storage, applying the same name rules as {@link #create}. */
	public void add(Dungeon dungeon) throws DungeonException {
		checkNameIsFree(dungeon.name());
		byKey.put(key(dungeon.name()), dungeon);
	}

	public Optional<Dungeon> get(String name) {
		return Optional.ofNullable(byKey.get(key(name)));
	}

	/** Like {@link #get} but refuses unknown names with an admin-facing message. */
	public Dungeon require(String name) throws DungeonException {
		return get(name).orElseThrow(() -> new DungeonException("No Dungeon named " + name));
	}

	/** Deletes a Dungeon; refused while it has an active Run. */
	public Dungeon delete(String name, Runs runs) throws DungeonException {
		Dungeon dungeon = require(name);
		if (runs.isLocked(dungeon.name())) {
			throw new DungeonException(dungeon.activeRunRefusal());
		}
		byKey.remove(key(name));
		return dungeon;
	}

	/**
	 * Makes {@code block} the Dungeon's Difficulty Board, refusing a block that is already another Dungeon's.
	 *
	 * @return the previous board block, whose lectern should be removed (empty if none or unchanged)
	 */
	public Optional<BlockLocation> placeBoard(Dungeon dungeon, BlockLocation block) throws DungeonException {
		Optional<Dungeon> owner = boardAt(block).filter(other -> other != dungeon);
		if (owner.isPresent()) {
			throw new DungeonException("That block is already " + owner.get().name() + "'s Difficulty Board");
		}
		BlockLocation old = dungeon.board();
		dungeon.setBoard(block);
		return old == null || old.equals(block) ? Optional.empty() : Optional.of(old);
	}

	public void setRoomSlotPos1(Dungeon dungeon, Room room, BlockLocation corner) throws DungeonException {
		change(dungeon, d -> d.setRoomSlotPos1(room, corner));
	}

	public void setRoomSlotPos2(Dungeon dungeon, Room room, BlockLocation corner) throws DungeonException {
		change(dungeon, d -> d.setRoomSlotPos2(room, corner));
	}

	public void setRoomSlot(Dungeon dungeon, Room room, BlockLocation corner1, BlockLocation corner2) throws DungeonException {
		change(dungeon, d -> d.setRoomSlot(room, corner1, corner2));
	}

	public void setRailsAreaPos1(Dungeon dungeon, BlockLocation corner) throws DungeonException {
		change(dungeon, d -> d.setRailsAreaPos1(corner));
	}

	public void setRailsAreaPos2(Dungeon dungeon, BlockLocation corner) throws DungeonException {
		change(dungeon, d -> d.setRailsAreaPos2(corner));
	}

	public void setRailsArea(Dungeon dungeon, BlockLocation corner1, BlockLocation corner2) throws DungeonException {
		change(dungeon, d -> d.setRailsArea(corner1, corner2));
	}

	/** Whether the Boss arena is built outside the maze's exit. */
	public void setMazeArena(Dungeon dungeon, boolean on) throws DungeonException {
		change(dungeon, d -> d.setMazeArena(on));
	}

	/**
	 * Sets up the whole Dungeon in its own dimension, as {@link ValleyLayout} says (SPEC.md section 18).
	 *
	 * @return what it changed beyond that, e.g. a Room it took away
	 */
	public List<String> applyValley(Dungeon dungeon, ValleyLayout layout) throws DungeonException {
		// Tried on a copy first, so a refusal changes nothing (not even the Start Point or the Boss).
		Dungeon probe = new Dungeon(dungeon.name());
		layout.applyTo(probe);
		for (BlockBox box : probe.builtBoxes().values()) {
			checkOverlap(dungeon, box);
		}
		List<String> notes = new ArrayList<>();
		change(dungeon, d -> notes.addAll(layout.applyTo(d)));
		return notes;
	}

	/** @param feet where the admin stands: on the grid's north-west corner */
	public void setMazeCorner(Dungeon dungeon, BlockLocation feet) throws DungeonException {
		change(dungeon, d -> d.setMazeCorner(feet));
	}

	/** The globe joins the edge cell nearest to where the admin stands. */
	public void setMazeStarter(Dungeon dungeon, BlockLocation near) throws DungeonException {
		change(dungeon, d -> d.setMazeStarter(near));
	}

	@FunctionalInterface
	private interface Change {
		void applyTo(Dungeon dungeon) throws DungeonException;
	}

	/**
	 * Refuses a change after which something that is built anew before a Run overlaps what is built for another
	 * Dungeon's. Overlaps from before this rule don't keep the rest from being changed.
	 */
	private void change(Dungeon dungeon, Change change) throws DungeonException {
		Map<Room, RoomSettings> before = dungeon.roomSettings();
		Map<String, BlockBox> boxesBefore = dungeon.builtBoxes();
		change.applyTo(dungeon);
		try {
			for (Map.Entry<String, BlockBox> built : dungeon.builtBoxes().entrySet()) {
				if (!built.getValue().equals(boxesBefore.get(built.getKey()))) {
					checkOverlap(dungeon, built.getValue());
				}
			}
		} catch (DungeonException e) {
			dungeon.restoreRooms(before);
			throw e;
		}
	}

	private void checkOverlap(Dungeon dungeon, BlockBox box) throws DungeonException {
		for (Dungeon other : byKey.values()) {
			if (other == dungeon) {
				continue;
			}
			for (Map.Entry<String, BlockBox> theirs : other.builtBoxes().entrySet()) {
				if (theirs.getValue().intersects(box)) {
					throw new DungeonException("That overlaps " + other.name() + "'s " + theirs.getKey());
				}
			}
		}
	}

	/** The Dungeon whose Difficulty Board is this block. */
	public Optional<Dungeon> boardAt(BlockLocation block) {
		return byKey.values().stream().filter(d -> block.equals(d.board())).findFirst();
	}

	/** All Dungeons, sorted by name ignoring case. */
	public List<Dungeon> all() {
		List<Dungeon> list = new ArrayList<>(byKey.values());
		list.sort(Comparator.comparing(d -> key(d.name())));
		return list;
	}

	private void checkNameIsFree(String name) throws DungeonException {
		if (RESERVED_NAMES.contains(key(name))) {
			throw new DungeonException("'" + name + "' is a reserved name");
		}
		if (!VALID_NAME.matcher(name).matches()) {
			throw new DungeonException("Dungeon names may only use letters, digits, _ and - (max 32)");
		}
		Optional<Dungeon> existing = get(name);
		if (existing.isPresent()) {
			throw new DungeonException(existing.get().name() + " already exists");
		}
	}

	private static String key(String name) {
		return name.toLowerCase(Locale.ROOT);
	}
}
