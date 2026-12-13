package se.metacraft.winter_dungeons.core.maze;

import se.metacraft.winter_dungeons.core.boss.ArenaDesign;
import se.metacraft.winter_dungeons.core.boss.MinionKind;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.InfoLine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * What only Room 4 needs (SPEC.md section 16): where the maze of the user's pieces stands. Unset parts are
 * {@code null}. Immutable; change it through {@link Dungeon}.
 *
 * @param corner   the grid's north-west corner at maze y 0 ({@link MazeGeometry#corner})
 * @param starter  the edge cell the globe joins
 * @param exit     the edge cell of the exit, whose door leads to the Boss
 * @param mobs     empty = all of Krampus' minions
 * @param mobCount before scaling; 0 = none
 * @param arena    whether the Boss arena is built outside the exit (SPEC.md section 18)
 */
public record MazeSettings(BlockLocation corner, MazeEdge starter, MazeEdge exit, List<MobEntry> mobs, int mobCount,
		boolean arena) {
	public static final int DEFAULT_MOB_COUNT = 24;
	public static final int MOST_MOBS = 200;
	public static final int MOST_MOB_WEIGHT = 1000;
	private static final List<MobEntry> DEFAULT_MOBS = Arrays.stream(MinionKind.values())
			.map(kind -> new MobEntry(kind.id(), kind.mazeWeight())).toList();
	public static final MazeSettings NONE = new MazeSettings(null, null, null, List.of(), DEFAULT_MOB_COUNT, false);

	/** A type of mob that appears in the maze; of weight 2 twice as often as of weight 1. */
	public record MobEntry(String type, int weight) {
	}

	public MazeSettings {
		mobs = List.copyOf(mobs);
	}

	/** Those that appear: the set ones, or the usual ones. */
	public List<MobEntry> mobsOrDefault() {
		return mobs.isEmpty() ? DEFAULT_MOBS : mobs;
	}

	public Optional<MazeGeometry> geometry() {
		return Optional.ofNullable(corner).map(c -> new MazeGeometry(MazeDesign.bundled(), c));
	}

	/** The grid, which is built anew before each Run; {@code null} until the corner is set. */
	public BlockBox box() {
		return geometry().map(MazeGeometry::grid).orElse(null);
	}

	/** Where the globe stands, once corner and starter are set. */
	public Optional<MazeGeometry.GlobePlace> globe() {
		return geometry().filter(g -> starter != null).map(g -> g.globe(starter));
	}

	/** The globe's box, or {@code null}. */
	public BlockBox globeBox() {
		return globe().map(MazeGeometry.GlobePlace::box).orElse(null);
	}

	/** Where the tree stands, or {@code null}. */
	public BlockBox tree() {
		return globe().map(MazeGeometry.GlobePlace::tree).orElse(null);
	}

	/** The exit's door, or {@code null}. */
	public BlockBox door() {
		return geometry().filter(g -> exit != null).map(g -> g.door(exit)).orElse(null);
	}

	/** Where the Boss arena stands, once corner and exit are set and it is wanted. */
	public Optional<MazeGeometry.ArenaPlace> arenaPlace() {
		return geometry().filter(g -> arena && exit != null).map(g -> g.arena(exit, ArenaDesign.bundled()));
	}

	/** The arena's box, or {@code null}. */
	public BlockBox arenaBox() {
		return arenaPlace().map(MazeGeometry.ArenaPlace::box).orElse(null);
	}

	/** Grid, globe and arena, those that are set. */
	public List<BlockBox> areas() {
		List<BlockBox> areas = new ArrayList<>();
		Optional.ofNullable(box()).ifPresent(areas::add);
		Optional.ofNullable(globeBox()).ifPresent(areas::add);
		Optional.ofNullable(arenaBox()).ifPresent(areas::add);
		return areas;
	}

	// ---- what is missing ----

	/** @param gate {@code null} if it isn't set */
	public List<String> missing(BlockBox gate, Point checkpoint) {
		List<String> missing = new ArrayList<>();
		if (corner == null) {
			missing.add("corner");
		}
		if (starter == null) {
			missing.add("starter (the globe's edge)");
		}
		if (exit == null) {
			missing.add("exit");
		}
		if (starter != null && exit != null) {
			MazeDesign design = MazeDesign.bundled();
			MazeLayout.problem(design, starter, exit).ifPresent(problem -> missing.add("other edges: " + problem));
			// One way in through one section, out through the other (user, 2026-12-11).
			if (design.section(starter.cell(design.gridCells()).x()) == design.section(exit.cell(design.gridCells()).x())) {
				missing.add("the globe and the exit in different sections (one gingerbread, one snow)");
			}
		}
		BlockBox globe = globeBox();
		if (checkpoint != null && globe != null && !globe.contains(checkpoint)) {
			missing.add("checkpoint in the globe");
		}
		BlockBox door = door();
		if (gate != null && door != null && !gate.contains(door)) {
			missing.add("Gate over the exit's door (" + DungeonInfo.describeBox(door) + ")");
		}
		return missing;
	}

	/** For {@code info}. */
	public List<InfoLine> describe() {
		List<InfoLine> lines = new ArrayList<>();
		BlockBox box = box();
		lines.add(new InfoLine("  Corner", DungeonInfo.describe(corner) + (box == null ? ""
				: " (grid " + DungeonInfo.describeBox(box) + ")")));
		BlockBox globe = globeBox();
		lines.add(new InfoLine("  Globe", starter == null ? "not set" : starter.text()
				+ (globe == null ? "" : " (" + DungeonInfo.describeBox(globe) + ")")));
		BlockBox door = door();
		lines.add(new InfoLine("  Exit", exit == null ? "not set" : exit.text()
				+ (door == null ? "" : " (door " + DungeonInfo.describeBox(door) + ")")));
		BlockBox arenaBox = arenaBox();
		lines.add(new InfoLine("  Arena", !arena ? "none" : arenaBox == null ? "on (needs corner and exit)"
				: DungeonInfo.describeBox(arenaBox)));
		lines.add(new InfoLine("  Mobs", mobCount == 0 ? "none" : mobCount + " of " + String.join(", ",
				mobsOrDefault().stream().map(m -> DungeonInfo.mobName(m.type()) + " (weight " + m.weight() + ")").toList())
				+ (mobs.isEmpty() ? " (default)" : "")));
		return lines;
	}

	// ---- changes ----

	public MazeSettings withArena(boolean on) {
		return new MazeSettings(corner, starter, exit, mobs, mobCount, on);
	}

	public MazeSettings withCorner(BlockLocation at) {
		return new MazeSettings(at, starter, exit, mobs, mobCount, arena);
	}

	/** The edge nearest to where the admin stands. */
	public MazeSettings withStarter(BlockLocation near) throws DungeonException {
		MazeEdge edge = requireGeometry().nearestEdge(near);
		if (edge.equals(exit)) {
			throw new DungeonException("The exit is at " + edge.text() + " - stand nearer another edge cell");
		}
		return new MazeSettings(corner, edge, exit, mobs, mobCount, arena);
	}

	public MazeSettings withExit(BlockLocation near) throws DungeonException {
		MazeEdge edge = requireGeometry().nearestEdge(near);
		if (edge.equals(starter)) {
			throw new DungeonException("The globe is at " + edge.text() + " - stand nearer another edge cell");
		}
		return new MazeSettings(corner, starter, edge, mobs, mobCount, arena);
	}

	private MazeGeometry requireGeometry() throws DungeonException {
		return geometry().orElseThrow(() -> new DungeonException("Set the maze's corner first"));
	}

	private MazeSettings withMobs(List<MobEntry> mobs, int mobCount) {
		return new MazeSettings(corner, starter, exit, mobs, mobCount, arena);
	}

	public MazeSettings withMob(String type, int weight, MazePlaces.MobSize size) throws DungeonException {
		if (weight < 1 || weight > MOST_MOB_WEIGHT) {
			throw new DungeonException("The weight must be 1 to " + MOST_MOB_WEIGHT);
		}
		if (!size.fits()) {
			throw new DungeonException(DungeonInfo.mobName(type) + " doesn't fit into the maze");
		}
		List<MobEntry> changed = new ArrayList<>(without(mobs, type));
		changed.add(new MobEntry(type, weight));
		return withMobs(changed, mobCount);
	}

	public MazeSettings withoutMob(String type) throws DungeonException {
		if (mobs.stream().noneMatch(mob -> mob.type().equals(type))) {
			throw new DungeonException("The Maze has no " + DungeonInfo.mobName(type));
		}
		return withMobs(without(mobs, type), mobCount);
	}

	private static List<MobEntry> without(Collection<MobEntry> mobs, String type) {
		return mobs.stream().filter(mob -> !mob.type().equals(type)).toList();
	}

	public MazeSettings withMobCount(int count) throws DungeonException {
		if (count < 0 || count > MOST_MOBS) {
			throw new DungeonException("The number of mobs must be 0 to " + MOST_MOBS);
		}
		return withMobs(mobs, count);
	}
}
