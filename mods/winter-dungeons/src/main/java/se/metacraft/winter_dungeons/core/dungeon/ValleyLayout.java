package se.metacraft.winter_dungeons.core.dungeon;

import se.metacraft.winter_dungeons.core.boss.ArenaDesign;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawPlace;
import se.metacraft.winter_dungeons.core.maze.MazeDesign;
import se.metacraft.winter_dungeons.core.maze.MazeEdge;
import se.metacraft.winter_dungeons.core.maze.MazeGeometry;
import se.metacraft.winter_dungeons.core.queue.EntranceGate;
import se.metacraft.winter_dungeons.core.rails.RailsMarkers;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.VariantMarkers;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Where everything of a Dungeon is in its own dimension with the user's Snowy Valley map (SPEC.md section 18), for
 * {@code /dungeon <name> valley}. The Queue Zone, the Difficulty Board and the Exit Point stay where the admin put
 * them, in their own world.
 *
 * <p>The way through: the village on the snow field before the ice wall (Room 1: the cart blows up the wall's gate of
 * plain ice), the path over the frozen lake to the castle, its hall, the globe at the hall's end, the maze (Room 3)
 * and, out of its exit, the Boss arena.
 */
public final class ValleyLayout {
	public static final String DIMENSION = "dungeons:snowy_valley";
	/** The Trigger whose box is the arena's floor: the Boss appears when somebody comes in. */
	public static final String ARENA_TRIGGER = "arena";

	/** Where the castle's hall ends: the globe's far doorway goes here (feet). */
	static final BlockLocation HALL_END = block(2, 94, -224);
	/**
	 * The castle's guards (user, 2026-12-11), who appear when the ice gate is blown up: two Gingerbread Arbalists on
	 * the ice spikes and the Frost Golem before the castle gate, all looking towards the ice wall (south).
	 */
	public static final Point GINGERBREAD_EAST = new Point(DIMENSION, 30.5, 99, -125.5, Side.SOUTH.yaw(), 0);
	public static final Point GINGERBREAD_WEST = new Point(DIMENSION, -15.5, 95, -114.5, Side.SOUTH.yaw(), 0);
	public static final Point FROST_GOLEM = new Point(DIMENSION, 2.5, 94, -149.5, Side.SOUTH.yaw(), 0);
	/** The dark oak fences closing the castle's entrance until the Frost Golem is dead. */
	public static final BlockBox CASTLE_FENCES = BlockBox.of(block(0, 94, -161), block(4, 98, -161));
	/**
	 * Where the castle's puzzles can appear once the Frost Golem is dead (user, 2026-12-11): in front of the 4×4
	 * squares of polished cinnabar the user placed on the map, each board facing away from its square (the one by the
	 * ice wall at x 23 lies on the floor, read from the south). {@link #castlePuzzles} of them are picked per Run.
	 */
	public static final List<JigsawPlace> CASTLE_JIGSAWS = List.of(
			new JigsawPlace(DIMENSION, -55, 77, 2, Side.EAST),
			new JigsawPlace(DIMENSION, 60, 77, -11, Side.WEST),
			new JigsawPlace(DIMENSION, 23, 87, -68, Side.SOUTH, true),
			new JigsawPlace(DIMENSION, -19, 79, -74, Side.SOUTH),
			new JigsawPlace(DIMENSION, 27, 80, -84, Side.NORTH),
			new JigsawPlace(DIMENSION, 0, 80, -91, Side.EAST),
			new JigsawPlace(DIMENSION, -20, 80, -117, Side.WEST),
			new JigsawPlace(DIMENSION, -2, 81, -130, Side.WEST),
			new JigsawPlace(DIMENSION, 0, 82, -150, Side.WEST));
	/** Castle puzzles per Participant (user, 2026-12-12). */
	public static final int CASTLE_PUZZLES_PER_PLAYER = 2;
	/** At most this many castle puzzles, however big the party. */
	public static final int MOST_CASTLE_PUZZLES = 8;

	/**
	 * How many puzzles must be solved for the castle's fences to open: 2 per Participant, at most 8 (and never more
	 * than there are places for).
	 */
	public static int castlePuzzles(int players) {
		return Math.min(Math.min(MOST_CASTLE_PUZZLES, CASTLE_JIGSAWS.size()), CASTLE_PUZZLES_PER_PLAYER * Math.max(1, players));
	}
	/**
	 * The way through the blown ice gate onto the bridge to the castle (user, 2026-12-12: the party goes in together the
	 * first time): they gather on the platform before the gate; everything north of the ice wall is beyond.
	 */
	public static final EntranceGate ICE_GATE_ENTRANCE = new EntranceGate(
			BlockBox.of(block(-14, 86, -76), block(12, 96, -64)), BlockBox.of(block(-200, 40, -800), block(200, 200, -78)));
	/**
	 * Presents in the Snowy Valley (user, 2026-12-12): 10 in all, over the village (Room 1), the castle's basin past the
	 * bridge (what the user calls Room 2) and the maze (Room 3).
	 */
	public static final int VILLAGE_PRESENTS = 4;
	public static final int BRIDGE_PRESENTS = 3;
	public static final int MAZE_PRESENTS = 3;
	/** Where the castle's presents may lie: what can be walked to from just past the ice gate, up to the hall's end. */
	public static final BlockBox CASTLE_AREA = BlockBox.of(block(-40, 75, -224), block(40, 110, -78));
	public static final BlockLocation CASTLE_ENTRY = block(-3, 89, -79);

	/**
	 * The invisible wall in the blown ice gate while the party gathers (user, 2026-12-21): the layer between the platform
	 * and what is beyond. Only its air is walled up, so the gate's frame stays.
	 */
	public static final BlockBox ICE_GATE_WALL = BlockBox.of(block(-7, 89, -77), block(1, 96, -77));
	/** Where somebody who still got through the ice gate too early is put back. */
	public static final Point ICE_GATE_WAIT = new Point(DIMENSION, -2.5, 89, -70.5, Side.NORTH.yaw(), 0);
	/**
	 * The way from the castle's hall into the globe with the Christmas tree (user, 2026-12-12): they gather at the
	 * hall's end; the corridor to the globe, the globe, the maze and the arena are beyond.
	 */
	public static final EntranceGate GLOBE_ENTRANCE = new EntranceGate(
			BlockBox.of(block(-2, 92, -223), block(6, 100, -212)), BlockBox.of(block(-200, 40, -800), block(200, 200, -225)));
	/** The invisible wall at the hall's end while the party gathers (user, 2026-12-21); only its air is walled up. */
	public static final BlockBox GLOBE_WALL = BlockBox.of(block(-2, 92, -224), block(6, 100, -224));
	/** Where somebody who still got into the globe too early is put back. */
	public static final Point GLOBE_WAIT = new Point(DIMENSION, 2.5, 94, -217.5, Side.NORTH.yaw(), 0);

	/**
	 * The five chests of the loot ceremony in the arena (user, 2026-12-13), a block apart, from the left;
	 * their fronts look south.
	 */
	public static final List<BlockLocation> LOOT_CHESTS = List.of(block(8, 88, -502), block(10, 88, -502),
			block(12, 88, -502), block(14, 88, -502), block(16, 88, -502));
	/** Where whoever chooses a chest is put down. */
	public static final Point LOOT_CHOOSER = new Point(DIMENSION, 12.5, 88, -498.5, Side.NORTH.yaw(), 10);
	/** Where the others float and watch from (user: 12 91 -497, feet; the camera is at their eyes), looking at the chests. */
	public static final Point LOOT_CAMERA = new Point(DIMENSION, 12.5, 92.62, -496.5, Side.NORTH.yaw(), 33);

	/** How far above the maze's highest blocks its roof of black concrete is (user, 2026-12-13). */
	static final int MAZE_ROOF_ABOVE = 4;

	/** The roof over a maze in the valley: one layer over the whole grid. Empty for a maze elsewhere. */
	public static Optional<BlockBox> mazeRoof(BlockBox grid) {
		int y = grid.maxY() + MAZE_ROOF_ABOVE;
		return grid.dimension().equals(DIMENSION)
				? Optional.of(new BlockBox(DIMENSION, grid.minX(), y, grid.minZ(), grid.maxX(), y, grid.maxZ()))
				: Optional.empty();
	}

	/** Which edge cell of the grid the globe joins (gingerbread), and where the exit is (snow, north). */
	static final int STARTER_INDEX = 7;
	static final int EXIT_INDEX = 8;

	private static final Point START = new Point(DIMENSION, -2.5, 73, 33.5, Side.NORTH.yaw(), 0);
	private static final BlockLocation AREA_POS1 = block(-46, 66, -74);
	private static final BlockLocation AREA_POS2 = block(36, 100, 34);
	private static final BlockLocation CART_START = block(-3, 73, 30);
	private static final BlockLocation STATION = block(-1, 77, -48);
	private static final BlockLocation GATE_END = block(-3, 89, -74);
	/** The pane of plain ice in the wall's passage, with its frame: only the ice is blown away. */
	private static final BlockLocation ICE_GATE_POS1 = block(-7, 89, -77);
	private static final BlockLocation ICE_GATE_POS2 = block(1, 96, -76);
	private static final Point RAILS_CHECKPOINT = new Point(DIMENSION, -1.5, 73, 32.5, Side.NORTH.yaw(), 0);
	/** How far into the globe from its far doorway the maze's checkpoint is. */
	private static final int INTO_GLOBE = 3;
	/**
	 * The arena's Trigger: this far round the middle, and this high above the floor. Just the ring: at 30 it reached the
	 * porch's corridor, so one player could bring Krampus before the rest had come (user, 2026-12-22).
	 */
	private static final int ARENA_REACH = 22;
	private static final int ARENA_HEIGHT = 12;

	private ValleyLayout() {
	}

	/** The one for the bundled map. */
	public static ValleyLayout bundled() {
		return new ValleyLayout();
	}

	private static BlockLocation block(int x, int y, int z) {
		return new BlockLocation(DIMENSION, x, y, z);
	}

	/** The maze's geometry: its corner put so that the globe's far doorway is at the hall's end. */
	public MazeGeometry maze() {
		MazeDesign design = MazeDesign.bundled();
		MazeGeometry probe = new MazeGeometry(design, block(0, 0, 0));
		MazeGeometry.GlobePlace globe = probe.globe(starter());
		BlockLocation far = globe.farDoorway();
		return new MazeGeometry(design, block(HALL_END.x() - far.x(), HALL_END.y() - far.y(), HALL_END.z() - far.z()));
	}

	MazeEdge starter() {
		return new MazeEdge(Side.SOUTH, STARTER_INDEX);
	}

	public MazeEdge exit() {
		return new MazeEdge(Side.NORTH, EXIT_INDEX);
	}

	/** Sets everything; what it changed beyond that is in the returned notes (e.g. a Room it took away). */
	List<String> applyTo(Dungeon dungeon) throws DungeonException {
		List<String> notes = new ArrayList<>();
		dungeon.setStart(START);
		if (dungeon.rooms().contains(Room.BRIDGE)) {
			dungeon.removeRoom(Room.BRIDGE);
			notes.add("the Bridge Room was taken away: there is none on the way through the valley");
		}

		dungeon.setRailsArea(AREA_POS1, AREA_POS2);
		dungeon.setRailsMarkers(m -> {
			VariantMarkers markers = VariantMarkers.NONE;
			markers = RailsMarkers.cartStart(markers, CART_START, Side.NORTH);
			markers = RailsMarkers.station(markers, 1, STATION);
			markers = RailsMarkers.gateEnd(markers, GATE_END);
			return RailsMarkers.entrance(markers, START);
		});
		dungeon.setRoomGatePos1(Room.RAILS, ICE_GATE_POS1);
		dungeon.setRoomGatePos2(Room.RAILS, ICE_GATE_POS2);
		dungeon.setRoomCheckpoint(Room.RAILS, RAILS_CHECKPOINT);

		MazeGeometry maze = maze();
		BlockLocation corner = maze.corner();
		dungeon.setMazeArena(false); // the old arena mustn't be in the way while the maze moves
		dungeon.setMazeCorner(new BlockLocation(DIMENSION, corner.x(), corner.y() + MazeGeometry.FEET, corner.z()));
		dungeon.setMazeStarter(maze.seam(starter()));
		dungeon.setMazeExit(maze.seam(exit()));
		dungeon.setMazeArena(true);
		MazeGeometry.GlobePlace globe = maze.globe(starter());
		BlockLocation doorway = globe.farDoorway();
		Side in = Side.NORTH; // from the hall into the globe
		dungeon.setRoomCheckpoint(Room.MAZE, new Point(DIMENSION, doorway.x() + 0.5 + in.dx() * INTO_GLOBE, doorway.y(),
				doorway.z() + 0.5 + in.dz() * INTO_GLOBE, in.yaw(), 0));

		MazeGeometry.ArenaPlace arena = maze.arena(exit(), ArenaDesign.bundled());
		BlockLocation middle = arena.middle();
		dungeon.setTriggerPos1(ARENA_TRIGGER, block(middle.x() - ARENA_REACH, middle.y(), middle.z() - ARENA_REACH));
		dungeon.setTriggerPos2(ARENA_TRIGGER, block(middle.x() + ARENA_REACH, middle.y() + ARENA_HEIGHT,
				middle.z() + ARENA_REACH));
		dungeon.setBossPoint(ARENA_TRIGGER, new Point(DIMENSION, middle.x() + 0.5, middle.y(), middle.z() + 0.5,
				exit().side().opposite().yaw(), 0));
		return notes;
	}
}
