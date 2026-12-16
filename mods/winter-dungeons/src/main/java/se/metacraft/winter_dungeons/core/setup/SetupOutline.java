package se.metacraft.winter_dungeons.core.setup;

import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.MobMarkers;
import se.metacraft.winter_dungeons.core.dungeon.SpawnPoint;
import se.metacraft.winter_dungeons.core.dungeon.Trigger;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawPlace;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawRun;
import se.metacraft.winter_dungeons.core.maze.MazeSettings;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.Variant;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What {@code /dungeon <name> show} draws for one Dungeon (SPEC.md section 8): box outlines for the
 * Queue Zone, Triggers, Gates, Slots and Variants, short vertical columns for the points. Only dots near the viewer are
 * returned, and big boxes get sparser dots, so the particle count per refresh stays bounded.
 */
public final class SetupOutline {
	/** Closest spacing between dots along a box edge, in blocks. */
	static final double MIN_SPACING = 0.5;
	/** Roughly the most dots one box outline gets; bigger boxes space them out. */
	static final int DOTS_PER_BOX = 240;
	/** Dots farther than this from the viewer are not sent. */
	public static final double RADIUS = 48;
	/** The most dots sent to one admin per refresh for one Dungeon. */
	public static final int MAX_DOTS = 800;
	private static final double COLUMN_HEIGHT = 2;
	private static final int COLUMN_DOTS = 8;
	private static final int ARROW_DOTS = 4;

	private record Dot(String dimension, OutlineDot dot) {
	}

	private final List<Dot> dots = new ArrayList<>();
	/** Those with a box, named as they are shown. */
	private final List<Trigger> triggers = new ArrayList<>();

	private SetupOutline() {
	}

	/** The name of the first Trigger whose box holds this position, if any. */
	public Optional<String> triggerAt(String dimension, double x, double y, double z) {
		return triggers.stream().filter(t -> t.box().contains(dimension, x, y, z)).map(Trigger::name).findFirst();
	}

	public static SetupOutline of(Dungeon dungeon) {
		SetupOutline outline = new SetupOutline();
		dungeon.triggers().forEach(t -> outline.trigger(t, t.name()));
		for (Room room : dungeon.rooms()) {
			for (Variant variant : dungeon.room(room).variants()) {
				MobMarkers.triggers(variant.markers())
						.forEach(t -> outline.trigger(t, t.name() + " (Variant " + variant.name() + ")"));
			}
		}
		// Points first, so the MAX_DOTS cap only ever thins out boxes.
		outline.column(OutlinePart.START, dungeon.start());
		outline.column(OutlinePart.EXIT, dungeon.exit());
		if (dungeon.bossPoint() != null) {
			outline.column(OutlinePart.BOSS, dungeon.bossPoint().position());
		}
		for (SpawnPoint spawn : dungeon.spawnPoints()) {
			outline.column(OutlinePart.SPAWN_POINT, spawn.position());
		}
		for (Room room : dungeon.rooms()) {
			outline.column(OutlinePart.CHECKPOINT, dungeon.room(room).checkpoint());
			dungeon.room(room).bridge().snowmenInOrder().forEach(point -> outline.column(OutlinePart.BRIDGE, point));
			dungeon.room(room).bridge().presents().forEach(point -> outline.column(OutlinePart.BRIDGE, point));
			for (Variant variant : dungeon.room(room).variants()) {
				variant.markers().all().forEach(marker -> outline.column(OutlinePart.MARKER, marker.point()));
			}
			dungeon.room(room).rails().markers().all().forEach(marker -> outline.column(OutlinePart.MARKER, marker.point()));
		}
		outline.box(OutlinePart.QUEUE_ZONE, dungeon.queueZone());
		for (Trigger trigger : dungeon.triggers()) {
			outline.box(OutlinePart.TRIGGER, trigger.box());
		}
		for (Room room : dungeon.rooms()) {
			outline.box(OutlinePart.GATE, dungeon.room(room).gate());
			outline.box(OutlinePart.SLOT, dungeon.room(room).slot());
			outline.box(OutlinePart.BRIDGE, dungeon.room(room).bridge().far());
			outline.box(OutlinePart.BRIDGE, dungeon.room(room).bridge().bounds());
			dungeon.room(room).bridge().jigsaws().forEach(place -> outline.jigsaw(place, JigsawRun.SMALL_SIZE));
			if (dungeon.room(room).bridge().finalJigsaw() != null) {
				outline.jigsaw(dungeon.room(room).bridge().finalJigsaw(), JigsawRun.FINAL_SIZE);
			}
			outline.maze(dungeon.room(room).maze());
			outline.box(OutlinePart.SLOT, dungeon.room(room).rails().area());
			dungeon.room(room).rails().markers().all().forEach(marker -> outline.box(OutlinePart.MARKER, marker.box()));
			for (Variant variant : dungeon.room(room).variants()) {
				outline.box(OutlinePart.VARIANT, variant.build());
				variant.markers().all().forEach(marker -> outline.box(OutlinePart.MARKER, marker.box()));
			}
		}
		return outline;
	}

	private void trigger(Trigger trigger, String shown) {
		if (trigger.box() != null) {
			triggers.add(new Trigger(shown, trigger.pos1(), trigger.pos2()));
		}
	}

	/**
	 * Only the Queue Zone box, drawn exactly as {@code show} draws it (same spacing, radius and cap): the
	 * outline players inside the zone see (SPEC.md section 13).
	 */
	public static SetupOutline queueZone(Dungeon dungeon) {
		SetupOutline outline = new SetupOutline();
		outline.box(OutlinePart.QUEUE_ZONE, dungeon.queueZone());
		return outline;
	}

	/** What an admin has selected: the box, and each corner's block. */
	public static SetupOutline selection(Selection selection) {
		SetupOutline outline = new SetupOutline();
		for (BlockLocation corner : List.of(selection.pos1(), selection.pos2()).stream().flatMap(Optional::stream).toList()) {
			outline.box(OutlinePart.SELECTION, BlockBox.of(corner, corner));
		}
		selection.box().ifPresent(box -> outline.box(OutlinePart.SELECTION, box));
		return outline;
	}

	/** The grid, the globe, the tree, the exit's door and the arena. */
	private void maze(MazeSettings maze) {
		box(OutlinePart.MAZE, maze.box());
		box(OutlinePart.MAZE, maze.globeBox());
		box(OutlinePart.MAZE, maze.tree());
		box(OutlinePart.MAZE, maze.door());
		box(OutlinePart.MAZE, maze.arenaBox());
	}

	/** Its box, and dots out of its middle to where it faces. */
	private void jigsaw(JigsawPlace place, int size) {
		box(OutlinePart.BRIDGE, place.box(size));
		Point first = place.centre(size, 0);
		Point last = place.centre(size, size * size - 1);
		for (int i = 1; i <= ARROW_DOTS; i++) {
			add(OutlinePart.BRIDGE, place.dimension(), (first.x() + last.x()) / 2 + i * MIN_SPACING * place.facing().dx(),
					(first.y() + last.y()) / 2, (first.z() + last.z()) / 2 + i * MIN_SPACING * place.facing().dz());
		}
	}

	/** A player-height column of dots from the point's feet position up. */
	private void column(OutlinePart part, Point point) {
		if (point == null) {
			return;
		}
		for (int i = 0; i <= COLUMN_DOTS; i++) {
			add(part, point.dimension(), point.x(), point.y() + COLUMN_HEIGHT * i / COLUMN_DOTS, point.z());
		}
	}

	/**
	 * The dots within {@link #RADIUS} blocks of a viewer in {@code dimension}, at most {@link #MAX_DOTS}
	 * (points first, then boxes, in setup order).
	 */
	public List<OutlineDot> dotsNear(String dimension, double x, double y, double z) {
		List<OutlineDot> near = new ArrayList<>();
		double radiusSq = RADIUS * RADIUS;
		for (Dot dot : dots) {
			OutlineDot d = dot.dot();
			double dx = d.x() - x, dy = d.y() - y, dz = d.z() - z;
			if (dot.dimension().equals(dimension) && dx * dx + dy * dy + dz * dz <= radiusSq) {
				near.add(d);
				if (near.size() == MAX_DOTS) {
					break;
				}
			}
		}
		return near;
	}

	/** The 12 edges of the box's outer faces (a block box spans {@code min} to {@code max + 1}). */
	private void box(OutlinePart part, BlockBox box) {
		if (box == null) {
			return;
		}
		double x0 = box.minX(), y0 = box.minY(), z0 = box.minZ();
		double x1 = box.maxX() + 1, y1 = box.maxY() + 1, z1 = box.maxZ() + 1;
		double perimeter = 4 * ((x1 - x0) + (y1 - y0) + (z1 - z0));
		double spacing = Math.max(MIN_SPACING, perimeter / DOTS_PER_BOX);
		String dim = box.dimension();
		for (double y : new double[] {y0, y1}) {
			for (double z : new double[] {z0, z1}) {
				edge(part, dim, spacing, x0, y, z, x1, y, z);
			}
		}
		for (double x : new double[] {x0, x1}) {
			for (double z : new double[] {z0, z1}) {
				edge(part, dim, spacing, x, y0, z, x, y1, z);
			}
		}
		for (double x : new double[] {x0, x1}) {
			for (double y : new double[] {y0, y1}) {
				edge(part, dim, spacing, x, y, z0, x, y, z1);
			}
		}
		for (double x : new double[] {x0, x1}) {
			for (double y : new double[] {y0, y1}) {
				for (double z : new double[] {z0, z1}) {
					add(part, dim, x, y, z);
				}
			}
		}
	}

	/** Evenly spaced dots strictly between two corners (corners are added once, by {@link #box}). */
	private void edge(OutlinePart part, String dim, double spacing,
			double ax, double ay, double az, double bx, double by, double bz) {
		double length = Math.abs(bx - ax) + Math.abs(by - ay) + Math.abs(bz - az);
		int segments = Math.max(1, (int) Math.round(length / spacing));
		for (int i = 1; i < segments; i++) {
			double t = (double) i / segments;
			add(part, dim, ax + (bx - ax) * t, ay + (by - ay) * t, az + (bz - az) * t);
		}
	}

	private void add(OutlinePart part, String dim, double x, double y, double z) {
		dots.add(new Dot(dim, new OutlineDot(part, x, y, z)));
	}
}
