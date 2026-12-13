package se.metacraft.winter_dungeons.core.dungeon;

import se.metacraft.winter_dungeons.core.bridge.BridgeSettings;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawPlace;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawRun;
import se.metacraft.winter_dungeons.core.maze.MazeGeometry;
import se.metacraft.winter_dungeons.core.maze.MazePlaces;
import se.metacraft.winter_dungeons.core.maze.MazeSettings;
import se.metacraft.winter_dungeons.core.rails.RailsMarkers;
import se.metacraft.winter_dungeons.core.rails.RailsSettings;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomSettings;
import se.metacraft.winter_dungeons.core.room.RoomsConfig;
import se.metacraft.winter_dungeons.core.room.Variant;
import se.metacraft.winter_dungeons.core.room.VariantMarkers;
import se.metacraft.winter_dungeons.core.run.Runs;
import se.metacraft.winter_dungeons.core.util.ColourSchemes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * One admin-built Dungeon's setup (SPEC.md section 1). Plain Java; no Minecraft types.
 * Unset parts are {@code null}.
 */
public final class Dungeon {
	public static final int DEFAULT_BASE_TIME_MINUTES = 60;
	public static final int MAX_DISPLAY_NAME = 32;
	/** Names of what is built, as in {@link #builtBoxes}. */
	private static final String MAZE = "maze";
	private static final String GLOBE = "maze's globe";
	private static final String ARENA = "Boss arena";
	private static final String RAILS_AREA = "Rails area";

	private final String name;
	private boolean open;
	private int baseTimeMinutes = DEFAULT_BASE_TIME_MINUTES;
	private OptionalInt maxPlayers = OptionalInt.empty();
	private BlockLocation queuePos1;
	private BlockLocation queuePos2;
	private Point start;
	private Point exit;
	private BlockLocation board;
	private String scheme = ColourSchemes.DEFAULT;
	/** {@code null} = players see {@link #name}. */
	private String displayName;
	/** By lower-case name. */
	private final Map<String, Trigger> triggers = new TreeMap<>();
	private final List<SpawnPoint> spawnPoints = new ArrayList<>();
	private BossPoint bossPoint;
	/** Only Rooms with at least one part set. */
	private final Map<Room, RoomSettings> rooms = new EnumMap<>(Room.class);

	public Dungeon(String name) {
		this.name = name;
	}

	/** A Dungeon as it was saved; refused if a value isn't allowed. */
	public static Dungeon restore(DungeonSetup setup) throws DungeonException {
		Dungeon dungeon = new Dungeon(setup.name());
		dungeon.open = setup.open();
		dungeon.setBaseTimeMinutes(setup.baseTimeMinutes());
		dungeon.setMaxPlayers(setup.maxPlayers());
		dungeon.scheme = setup.scheme();
		if (setup.displayName().isPresent()) {
			dungeon.setDisplayName(setup.displayName().get());
		}
		dungeon.queuePos1 = setup.queuePos1();
		dungeon.queuePos2 = setup.queuePos2();
		dungeon.start = setup.start();
		dungeon.exit = setup.exit();
		dungeon.board = setup.board();
		setup.triggers().forEach(trigger -> dungeon.triggers.put(Trigger.key(trigger.name()), trigger));
		dungeon.spawnPoints.addAll(setup.spawnPoints());
		dungeon.spawnPoints.sort(Comparator.comparingInt(SpawnPoint::number));
		dungeon.bossPoint = setup.boss();
		dungeon.rooms.putAll(setup.rooms());
		dungeon.rooms.values().removeIf(RoomSettings.NONE::equals);
		return dungeon;
	}

	/** What is saved; {@link #restore} makes the same Dungeon of it. */
	public DungeonSetup setup() {
		return new DungeonSetup(name, open, baseTimeMinutes, maxPlayers, scheme, customDisplayName(), queuePos1, queuePos2,
				start, exit, board, triggers(), spawnPoints(), bossPoint, roomSettings());
	}

	public String name() {
		return name;
	}

	public boolean isOpen() {
		return open;
	}

	/**
	 * Whether players can start Runs: it is open, and no Room has become incomplete since (its Slot was resized, its last
	 * Variant removed, ...; SPEC.md section 16). Too few spots for presents don't count.
	 */
	public boolean letsPlayersIn() {
		return open && missingRoomParts().isEmpty();
	}

	/** {@link #open(RoomsConfig)} with the default settings. */
	public void open() throws DungeonException {
		open(RoomsConfig.defaults());
	}

	/** Opens the Dungeon for Runs; refused with the missing list while it isn't complete. */
	public void open(RoomsConfig config) throws DungeonException {
		List<String> missing = missingParts(config);
		if (!missing.isEmpty()) {
			throw new DungeonException(name + " is missing: " + String.join(", ", missing));
		}
		this.open = true;
	}

	/** Closes the Dungeon. An active Run is not affected and finishes normally. */
	public void close() {
		this.open = false;
	}

	/** Everything that keeps the Dungeon from being opened, in display order. Empty means complete. */
	public List<String> missingParts(RoomsConfig config) {
		List<String> missing = new ArrayList<>(missingParts());
		missing.addAll(missingPresentSpots(config.mostPresents()));
		return missing;
	}

	/**
	 * The Rooms with too few marked spots for this many presents. There are only presents where there is a christmas
	 * tree to turn them in at, so with a Maze.
	 */
	public List<String> missingPresentSpots(int presents) {
		List<String> missing = new ArrayList<>();
		if (!rooms.containsKey(Room.MAZE)) {
			return missing;
		}
		if (rooms.containsKey(Room.BRIDGE)) {
			checkPresentSpots(missing, "Bridge", room(Room.BRIDGE).bridge().presents().size(), presents);
		}
		return missing;
	}

	private static void checkPresentSpots(List<String> missing, String where, int spots, int presents) {
		if (spots < presents) {
			missing.add(where + " present spots (" + spots + " of " + presents + ")");
		}
	}

	/**
	 * The required parts (SPEC.md section 1) that aren't set, in display order. Empty means complete.
	 * Every box Trigger used by a spawn point or the Boss needs both corners. Rooms are optional, but one with some
	 * parts set needs all of them (section 16).
	 */
	public List<String> missingParts() {
		List<String> missing = new ArrayList<>();
		if (queueZone() == null) {
			missing.add("Queue Zone");
		}
		if (start == null) {
			missing.add("Start Point");
		}
		if (exit == null) {
			missing.add("Exit Point");
		}
		if (board == null) {
			missing.add("Difficulty Board");
		}
		if (bossPoint == null) {
			missing.add("Boss point");
		}
		for (String trigger : usedTriggers()) {
			if (needsCorners(trigger)) {
				missing.add("Trigger " + trigger);
			}
		}
		missing.addAll(missingRoomParts());
		return missing;
	}

	/** Those of the {@link #missingParts()} that belong to Rooms. */
	public List<String> missingRoomParts() {
		List<String> missing = new ArrayList<>();
		rooms.forEach((room, settings) ->
				settings.missing(room).forEach(part -> missing.add(room.displayName() + " " + part)));
		return missing;
	}

	/** The Queue Zone box, or {@code null} unless both corners are set in the same dimension. */
	public BlockBox queueZone() {
		return BlockBox.of(queuePos1, queuePos2);
	}

	public int baseTimeMinutes() {
		return baseTimeMinutes;
	}

	public void setBaseTimeMinutes(int minutes) throws DungeonException {
		if (minutes < 1) {
			throw new DungeonException("Time limit must be at least 1 minute");
		}
		this.baseTimeMinutes = minutes;
	}

	/** The colour scheme's name (SPEC.md section 13); look the colours up with {@link ColourSchemes#of}. */
	public String scheme() {
		return scheme;
	}

	/** @throws DungeonException if the config has no scheme of that name */
	public void setScheme(String name, ColourSchemes schemes) throws DungeonException {
		if (!schemes.has(name)) {
			throw new DungeonException("Unknown colour scheme " + name + " (schemes: "
					+ String.join(", ", schemes.names()) + ")");
		}
		this.scheme = name.toLowerCase(java.util.Locale.ROOT);
	}

	/** The name players see (SPEC.md section 13 "Display name"): the display name if set, else the Dungeon name. */
	public String displayName() {
		return displayName != null ? displayName : name;
	}

	/** The admin-set display name, empty when players see the Dungeon name. */
	public Optional<String> customDisplayName() {
		return Optional.ofNullable(displayName);
	}

	/** Trimmed; spaces allowed. @throws DungeonException if blank, over 32 characters or containing {@code §} */
	public void setDisplayName(String text) throws DungeonException {
		String trimmed = text == null ? "" : text.strip();
		if (trimmed.isEmpty()) {
			throw new DungeonException("Display name can't be empty");
		}
		if (trimmed.length() > MAX_DISPLAY_NAME) {
			throw new DungeonException("Display name can be at most " + MAX_DISPLAY_NAME + " characters (that one has "
					+ trimmed.length() + ")");
		}
		if (trimmed.indexOf('§') >= 0) {
			throw new DungeonException("Display name can't contain §");
		}
		this.displayName = trimmed;
	}

	/** Players see the Dungeon name again. */
	public void resetDisplayName() {
		this.displayName = null;
	}

	public OptionalInt maxPlayers() {
		return maxPlayers;
	}

	public void setMaxPlayers(OptionalInt maxPlayers) throws DungeonException {
		if (maxPlayers.isPresent() && maxPlayers.getAsInt() < 1) {
			throw new DungeonException("Max players must be at least 1");
		}
		this.maxPlayers = maxPlayers;
	}

	public BlockLocation queuePos1() {
		return queuePos1;
	}

	public void setQueuePos1(BlockLocation corner) {
		this.queuePos1 = corner;
	}

	public BlockLocation queuePos2() {
		return queuePos2;
	}

	public void setQueuePos2(BlockLocation corner) {
		this.queuePos2 = corner;
	}

	public Point start() {
		return start;
	}

	public void setStart(Point start) {
		this.start = start;
	}

	public Point exit() {
		return exit;
	}

	public void setExit(Point exit) {
		this.exit = exit;
	}

	/** The Difficulty Board lectern's block. Use {@link Dungeons#placeBoard} so two Dungeons can't share one. */
	public BlockLocation board() {
		return board;
	}

	public void setBoard(BlockLocation board) {
		this.board = board;
	}

	/** Box Triggers, sorted by name ignoring case. The {@code start} Trigger is implicit and not listed. */
	public List<Trigger> triggers() {
		return List.copyOf(triggers.values());
	}

	public Optional<Trigger> trigger(String name) {
		return Optional.ofNullable(triggers.get(Trigger.key(name)));
	}

	/** Creates the Trigger or moves its first corner. */
	public Trigger setTriggerPos1(String name, BlockLocation corner) throws DungeonException {
		return reshape(name, t -> new Trigger(t.name(), corner, t.pos2()));
	}

	/** Creates the Trigger or moves its second corner. */
	public Trigger setTriggerPos2(String name, BlockLocation corner) throws DungeonException {
		return reshape(name, t -> new Trigger(t.name(), t.pos1(), corner));
	}

	private Trigger reshape(String name, DungeonEdit<Trigger> change) throws DungeonException {
		Trigger.checkBoxName(name);
		Trigger changed = change.apply(trigger(name).orElse(new Trigger(name, null, null)));
		triggers.put(Trigger.key(name), changed);
		return changed;
	}

	/** Removes a Trigger; refused while spawn points or the Boss use it. */
	public Trigger removeTrigger(String name) throws DungeonException {
		Trigger trigger = trigger(name)
				.orElseThrow(() -> new DungeonException(this.name + " has no Trigger named " + name));
		if (usedTriggers().contains(trigger.name())) {
			List<String> users = new ArrayList<>();
			List<SpawnPoint> points = spawnPointsOf(name);
			if (!points.isEmpty()) {
				users.add("spawn point " + points.stream().map(p -> "#" + p.number()).collect(Collectors.joining(", ")));
			}
			if (bossPoint != null && bossPoint.trigger().equalsIgnoreCase(name)) {
				users.add("the Boss");
			}
			throw new DungeonException("Trigger " + trigger.name() + " is used by " + String.join(" and ", users));
		}
		triggers.remove(Trigger.key(name));
		return trigger;
	}

	/** The Boss point, or {@code null} if not set. */
	public BossPoint bossPoint() {
		return bossPoint;
	}

	/**
	 * Sets or replaces the Boss point. Like a spawn point, its Trigger doesn't have to exist yet; until it has
	 * both corners the Dungeon is incomplete.
	 */
	public BossPoint setBossPoint(String trigger, Point position) throws DungeonException {
		this.bossPoint = new BossPoint(triggerNameFor(trigger), position);
		return bossPoint;
	}

	/** Unsets the Boss point (tests and loading only; admins replace it). */
	public void clearBossPoint() {
		this.bossPoint = null;
	}

	/** {@code start}, an existing Trigger's spelling, or a new valid name. */
	private String triggerNameFor(String trigger) throws DungeonException {
		if (Trigger.isStart(trigger)) {
			return Trigger.START;
		}
		Trigger.checkName(trigger);
		return trigger(trigger).map(Trigger::name).orElse(trigger);
	}

	/** The Rooms this Dungeon has (at least one part set), in play order. */
	public List<Room> rooms() {
		return List.copyOf(rooms.keySet());
	}

	/** A Room's setup, {@link RoomSettings#NONE} if the Dungeon doesn't have it. */
	public RoomSettings room(Room room) {
		return rooms.getOrDefault(room, RoomSettings.NONE);
	}

	public void setRoomGatePos1(Room room, BlockLocation corner) throws DungeonException {
		setRoom(room, room(room).withGatePos1(corner));
	}

	public void setRoomGatePos2(Room room, BlockLocation corner) throws DungeonException {
		setRoom(room, room(room).withGatePos2(corner));
	}

	public void setRoomCheckpoint(Room room, Point checkpoint) throws DungeonException {
		setRoom(room, room(room).withCheckpoint(checkpoint));
	}

	/** Admins change Slots, the maze and its tree through {@link Dungeons}. */
	public void setRoomSlotPos1(Room room, BlockLocation corner) throws DungeonException {
		setRoomSlot(room, room(room).withSlotPos1(corner));
	}

	public void setRoomSlotPos2(Room room, BlockLocation corner) throws DungeonException {
		setRoomSlot(room, room(room).withSlotPos2(corner));
	}

	void setRoomSlot(Room room, BlockLocation corner1, BlockLocation corner2) throws DungeonException {
		setRoomSlot(room, room(room).withSlotPos1(corner1).withSlotPos2(corner2));
	}

	private void setRoomSlot(Room room, RoomSettings settings) throws DungeonException {
		String own = slotName(room);
		Map<String, BlockBox> others = builtBoxes();
		others.remove(own);
		BlockBox slot = settings.slot();
		for (Map.Entry<String, BlockBox> other : others.entrySet()) {
			if (isWholeSlot(slot) && other.getValue().intersects(slot)) {
				throw new DungeonException("That overlaps the " + other.getKey());
			}
		}
		setRoom(room, settings);
	}

	private static String slotName(Room room) {
		return room.displayName() + " Slot";
	}

	/** A too big box is one whose other corner is still to be moved; nothing can be saved for it. */
	private static boolean isWholeSlot(BlockBox slot) {
		return slot != null && slot.volume() <= RoomSettings.MAX_SLOT_BLOCKS;
	}

	/** What is built anew before each Run, by name. */
	Map<String, BlockBox> builtBoxes() {
		Map<String, BlockBox> boxes = new LinkedHashMap<>();
		rooms.forEach((room, settings) -> {
			if (isWholeSlot(settings.slot())) {
				boxes.put(slotName(room), settings.slot());
			}
		});
		BlockBox railsArea = rails().area();
		if (isWholeSlot(railsArea)) {
			boxes.put(RAILS_AREA, railsArea);
		}
		if (maze().box() != null) {
			boxes.put(MAZE, maze().box());
		}
		if (maze().arenaBox() != null) {
			boxes.put(ARENA, maze().arenaBox());
		}
		if (maze().globeBox() != null) {
			boxes.put(GLOBE, maze().globeBox());
		}
		return boxes;
	}

	/** @param number from 1 */
	public void setBridgeSnowman(int number, Point point) throws DungeonException {
		setBridge(b -> b.withSnowman(number, point));
	}

	public void setBridgeFarPos1(BlockLocation corner) throws DungeonException {
		setBridge(b -> b.withFarPos1(corner));
	}

	public void setBridgeFarPos2(BlockLocation corner) throws DungeonException {
		setBridge(b -> b.withFarPos2(corner));
	}

	public void setBridgeBoundsPos1(BlockLocation corner) throws DungeonException {
		setBridge(b -> b.withBoundsPos1(corner));
	}

	public void setBridgeBoundsPos2(BlockLocation corner) throws DungeonException {
		setBridge(b -> b.withBoundsPos2(corner));
	}

	/** A place for a small jigsaw of the Bridge, at the bottom middle and facing as the point does. Returns its number. */
	public int addJigsaw(Point point) throws DungeonException {
		setBridge(b -> b.withJigsaw(JigsawPlace.at(point, JigsawRun.SMALL_SIZE)));
		return room(Room.BRIDGE).bridge().jigsaws().size();
	}

	/** @param number from 1; those after it move up */
	public JigsawPlace removeJigsaw(int number) throws DungeonException {
		List<JigsawPlace> before = room(Room.BRIDGE).bridge().jigsaws();
		setBridge(b -> b.withoutJigsaw(number));
		return before.get(number - 1);
	}

	public void setFinalJigsaw(Point point) throws DungeonException {
		setBridge(b -> b.withFinalJigsaw(JigsawPlace.at(point, JigsawRun.FINAL_SIZE)));
	}

	/** A spot for presents in the Bridge Room. Returns its number. */
	public int addBridgePresent(Point spot) throws DungeonException {
		setBridge(b -> b.withPresent(spot));
		return room(Room.BRIDGE).bridge().presents().size();
	}

	/** @param number from 1; those after it move up */
	public Point removeBridgePresent(int number) throws DungeonException {
		List<Point> before = room(Room.BRIDGE).bridge().presents();
		setBridge(b -> b.withoutPresent(number));
		return before.get(number - 1);
	}

	private void setBridge(DungeonEdit<BridgeSettings> change) throws DungeonException {
		RoomSettings settings = room(Room.BRIDGE);
		setRoom(Room.BRIDGE, settings.with(change.apply(settings.bridge())));
	}

	/** The maze's corner: where the grid's north-west corner is, its floor 1 below the feet (SPEC.md section 16). */
	public void setMazeCorner(BlockLocation feet) throws DungeonException {
		setMazeAreas(maze().withCorner(new BlockLocation(feet.dimension(), feet.x(), feet.y() - MazeGeometry.FEET, feet.z())));
	}

	/** The edge cell nearest to where the admin stands is where the globe joins the grid. */
	public void setMazeStarter(BlockLocation near) throws DungeonException {
		setMazeAreas(maze().withStarter(near));
	}

	/** Whether the Boss arena is built outside the maze's exit (SPEC.md section 18). */
	void setMazeArena(boolean on) throws DungeonException {
		setMazeAreas(maze().withArena(on));
	}

	/** The grid, the globe and the arena mustn't overlap a Slot or the Rails area. */
	private void setMazeAreas(MazeSettings changed) throws DungeonException {
		for (BlockBox area : changed.areas()) {
			for (Room other : rooms()) {
				BlockBox slot = room(other).slot();
				if (isWholeSlot(slot) && slot.intersects(area)) {
					throw new DungeonException("That overlaps the " + slotName(other));
				}
			}
			BlockBox railsArea = rails().area();
			if (isWholeSlot(railsArea) && railsArea.intersects(area)) {
				throw new DungeonException("That overlaps the " + RAILS_AREA);
			}
		}
		setMaze(changed);
	}

	// ---- Room 1's area and markers ----

	/** Admins change it through {@link Dungeons}: it is built anew before each Run. */
	void setRailsAreaPos1(BlockLocation corner) throws DungeonException {
		setRailsArea(rails().withAreaPos1(corner));
	}

	void setRailsAreaPos2(BlockLocation corner) throws DungeonException {
		setRailsArea(rails().withAreaPos2(corner));
	}

	public void setRailsArea(BlockLocation corner1, BlockLocation corner2) throws DungeonException {
		setRailsArea(rails().withAreaPos1(corner1).withAreaPos2(corner2));
	}

	private void setRailsArea(RailsSettings changed) throws DungeonException {
		BlockBox area = changed.area();
		Map<String, BlockBox> others = builtBoxes();
		others.remove(RAILS_AREA);
		for (Map.Entry<String, BlockBox> other : others.entrySet()) {
			if (isWholeSlot(area) && other.getValue().intersects(area)) {
				throw new DungeonException("That overlaps the " + other.getKey());
			}
		}
		setRoom(Room.RAILS, room(Room.RAILS).with(changed));
	}

	/** Cart start, stations, gate end and entrance, where they are in the world ({@link RailsMarkers}). */
	public void setRailsMarkers(DungeonEdit<VariantMarkers> change) throws DungeonException {
		RailsSettings rails = rails();
		setRoom(Room.RAILS, room(Room.RAILS).with(rails.withMarkers(change.apply(rails.markers()))));
	}

	private RailsSettings rails() {
		return room(Room.RAILS).rails();
	}

	/** The grid, if its corner is set. */
	public Optional<BlockBox> mazeBox() {
		return Optional.ofNullable(maze().box());
	}

	/**
	 * The edge cell nearest to where the admin stands is the exit's. Also makes its door the Gate, unless a Gate set by
	 * hand already covers it.
	 */
	public void setMazeExit(BlockLocation near) throws DungeonException {
		MazeSettings before = maze();
		MazeSettings changed = before.withExit(near);
		BlockBox oldDoor = before.door();
		setMaze(changed);
		RoomSettings settings = room(Room.MAZE);
		BlockBox door = changed.door();
		boolean byHand = settings.gate() != null && !settings.gate().equals(oldDoor) && settings.gate().contains(door);
		if (!byHand) {
			setRoom(Room.MAZE, settings.withGatePos1(new BlockLocation(door.dimension(), door.minX(), door.minY(), door.minZ()))
					.withGatePos2(new BlockLocation(door.dimension(), door.maxX(), door.maxY(), door.maxZ())));
		}
	}

	/**
	 * Adds the type, or changes its weight.
	 *
	 * @param size of a mob type by its id, empty if there is no such type (the game's registry decides)
	 */
	public void addMazeMob(String type, int weight, Function<String, Optional<MazePlaces.MobSize>> size)
			throws DungeonException {
		setMaze(maze().withMob(type, weight, size.apply(type)
				.orElseThrow(() -> new DungeonException(type + " is not a mob type"))));
	}

	public void removeMazeMob(String type) throws DungeonException {
		setMaze(maze().withoutMob(type));
	}

	public void setMazeMobCount(int count) throws DungeonException {
		setMaze(maze().withMobCount(count));
	}

	private MazeSettings maze() {
		return room(Room.MAZE).maze();
	}

	private void setMaze(MazeSettings changed) throws DungeonException {
		setRoom(Room.MAZE, room(Room.MAZE).with(changed));
	}

	public Optional<Variant> variant(Room room, String name) {
		return room(room).variant(name);
	}

	/** Creates the Variant or moves the first corner of where it is built. */
	public Variant setVariantPos1(Room room, String name, BlockLocation corner) throws DungeonException {
		return reshapeVariant(room, name, v -> v.withPos1(corner));
	}

	/** Creates the Variant or moves the second corner of where it is built. */
	public Variant setVariantPos2(Room room, String name, BlockLocation corner) throws DungeonException {
		return reshapeVariant(room, name, v -> v.withPos2(corner));
	}

	private Variant reshapeVariant(Room room, String name, DungeonEdit<Variant> change) throws DungeonException {
		if (!Dungeons.VALID_NAME.matcher(name).matches()) {
			throw new DungeonException("Variant names may only use letters, digits, _ and - (max 32)");
		}
		Variant changed = change.apply(variant(room, name).orElse(Variant.named(name)));
		setRoom(room, room(room).with(changed));
		return changed;
	}

	/** Changes the markers of where the Variant is built; they count once it is saved again. */
	public Variant setVariantMarkers(Room room, String name, DungeonEdit<VariantMarkers> change) throws DungeonException {
		Variant variant = requireVariant(room, name);
		Variant changed = variant.withMarkers(change.apply(variant.markers()));
		setRoom(room, room(room).with(changed));
		return changed;
	}

	/**
	 * Also refuses a build in a Slot of this Dungeon during a Run, which changes what stands there.
	 *
	 * @return the box its template is taken from
	 */
	public BlockBox checkVariantSave(Room room, String name, Runs runs) throws DungeonException {
		BlockBox build = checkVariantSave(room, name);
		for (Map.Entry<Room, RoomSettings> other : rooms.entrySet()) {
			BlockBox slot = other.getValue().slot();
			if (slot != null && slot.intersects(build) && runs.isLocked(this.name)) {
				throw new DungeonException("Variant " + requireVariant(room, name).name() + " lies in the "
						+ slotName(other.getKey()) + ", and " + activeRunRefusal());
			}
		}
		return build;
	}

	/** {@code Winter has an active Run - wait for it to end}. */
	String activeRunRefusal() {
		return name + " has an active Run - wait for it to end";
	}

	/**
	 * Refuses a Variant that can't be saved as it is.
	 *
	 * @return the box its template is taken from
	 */
	public BlockBox checkVariantSave(Room room, String name) throws DungeonException {
		Variant variant = requireVariant(room, name);
		BlockBox build = variant.build();
		if (build == null) {
			throw new DungeonException("Variant " + variant.name() + " needs pos1 and pos2 in the same dimension");
		}
		BlockBox slot = room(room).slot();
		if (slot == null) {
			throw new DungeonException("Set the " + room.displayName() + " Slot's pos1 and pos2 first");
		}
		if (!build.size().equals(slot.size())) {
			throw new DungeonException("Variant " + variant.name() + " is " + build.size() + ", but the "
					+ room.displayName() + " Slot is " + slot.size());
		}
		if (build.volume() > RoomSettings.MAX_SLOT_BLOCKS) {
			throw new DungeonException("Variant " + variant.name() + " has " + build.volume() + " blocks (at most "
					+ RoomSettings.MAX_SLOT_BLOCKS + ")");
		}
		var outside = variant.markers().outside(build);
		if (outside.isPresent()) {
			throw new DungeonException(outside.get().kind() + " lies outside Variant " + variant.name());
		}
		List<String> missing = room.missingMarkers(variant.markers());
		if (!missing.isEmpty()) {
			throw new DungeonException("Variant " + variant.name() + " still needs: " + String.join(", ", missing));
		}
		return build;
	}

	/** The Variant's template was saved: from now on it, with its markers, is what gets pasted. */
	public Variant saveVariant(Room room, String name, long nowMillis) throws DungeonException {
		BlockBox build = checkVariantSave(room, name);
		Variant variant = requireVariant(room, name);
		Variant saved = variant.withSaved(new Variant.Saved(build.size(), variant.markers().relativeTo(build), nowMillis));
		setRoom(room, room(room).with(saved));
		return saved;
	}

	public Variant removeVariant(Room room, String name) throws DungeonException {
		Variant variant = requireVariant(room, name);
		RoomSettings left = room(room).without(name);
		if (left.equals(RoomSettings.NONE)) {
			rooms.remove(room);
		} else {
			setRoom(room, left);
		}
		return variant;
	}

	public Variant requireVariant(Room room, String name) throws DungeonException {
		return variant(room, name).orElseThrow(() -> new DungeonException(
				this.name + " has no " + room.displayName() + " Variant named " + name));
	}

	private void setRoom(Room room, RoomSettings settings) throws DungeonException {
		BlockBox gate = settings.gate();
		if (gate != null && gate.volume() > RoomSettings.MAX_GATE_BLOCKS) {
			throw new DungeonException("That Gate would have " + gate.volume() + " blocks (at most "
					+ RoomSettings.MAX_GATE_BLOCKS + ")");
		}
		rooms.put(room, settings);
	}

	/** The Dungeon no longer has this Room. */
	public void removeRoom(Room room) throws DungeonException {
		if (rooms.remove(room) == null) {
			throw new DungeonException(name + " has no " + room.displayName() + " Room");
		}
	}

	/** All Rooms' setup, to go back to with {@link #restoreRooms}. */
	Map<Room, RoomSettings> roomSettings() {
		return Map.copyOf(rooms);
	}

	void restoreRooms(Map<Room, RoomSettings> settings) {
		rooms.clear();
		rooms.putAll(settings);
	}

	/** Spawn points, by number. */
	public List<SpawnPoint> spawnPoints() {
		return List.copyOf(spawnPoints);
	}

	/** The spawn points belonging to a Trigger (name ignoring case). */
	public List<SpawnPoint> spawnPointsOf(String trigger) {
		return spawnPoints.stream().filter(p -> p.trigger().equalsIgnoreCase(trigger)).toList();
	}

	/**
	 * Adds a spawn point numbered one above the highest existing number. The Trigger doesn't have to exist
	 * yet; until it has both corners the Dungeon is incomplete.
	 *
	 * @param isMobType whether an entity type id names a mob type (the game's registry decides)
	 */
	public SpawnPoint addSpawnPoint(String trigger, String type, int baseCount, Point position,
			Predicate<String> isMobType) throws DungeonException {
		SpawnPoint.check(type, baseCount, isMobType);
		return addSpawnPoint(trigger, type, baseCount, position);
	}

	/** Like the public overload, accepting any type id (test fixtures). */
	public SpawnPoint addSpawnPoint(String trigger, String type, int baseCount, Point position) throws DungeonException {
		SpawnPoint.check(type, baseCount, any -> true);
		String triggerName = triggerNameFor(trigger);
		int number = spawnPoints.stream().mapToInt(SpawnPoint::number).max().orElse(0) + 1;
		SpawnPoint point = new SpawnPoint(number, triggerName, type, baseCount, position);
		spawnPoints.add(point);
		return point;
	}

	public SpawnPoint removeSpawnPoint(int number) throws DungeonException {
		SpawnPoint point = spawnPoints.stream().filter(p -> p.number() == number).findFirst()
				.orElseThrow(() -> new DungeonException(name + " has no spawn point #" + number));
		spawnPoints.remove(point);
		return point;
	}

	/** The spawn point closest to {@code where}, in the same dimension. */
	public SpawnPoint nearestSpawnPoint(Point where) throws DungeonException {
		return SpawnPoint.nearest(spawnPoints, where)
				.orElseThrow(() -> new DungeonException(name + " has no spawn points in this dimension"));
	}

	/**
	 * The Triggers that spawn points or the Boss use, each once (ignoring case), in spawn-point order then the
	 * Boss. Includes {@code start} if used. Existing Triggers have their own spelling; the others (not created
	 * yet) are spelled as first used.
	 */
	public List<String> usedTriggers() {
		List<String> users = new ArrayList<>(spawnPoints.stream().map(SpawnPoint::trigger).toList());
		if (bossPoint != null) {
			users.add(bossPoint.trigger());
		}
		Map<String, String> used = new LinkedHashMap<>();
		for (String name : users) {
			used.putIfAbsent(Trigger.key(name),
					Trigger.isStart(name) ? Trigger.START : trigger(name).map(Trigger::name).orElse(name));
		}
		return List.copyOf(used.values());
	}

	/** A box Trigger (not {@code start}) that doesn't exist yet or lacks a corner. */
	public boolean needsCorners(String trigger) {
		return !Trigger.isStart(trigger) && trigger(trigger).map(Trigger::box).orElse(null) == null;
	}
}
