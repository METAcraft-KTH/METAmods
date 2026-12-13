package se.metacraft.winter_dungeons.core.setup;

import se.metacraft.winter_dungeons.core.dungeon.BossPoint;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.SpawnPoint;
import se.metacraft.winter_dungeons.core.dungeon.Trigger;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomSettings;
import se.metacraft.winter_dungeons.core.room.RoomsConfig;
import se.metacraft.winter_dungeons.core.room.Variant;
import se.metacraft.winter_dungeons.core.util.Clock;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;

/** Builds the lines of {@code /dungeon <name> info} (SPEC.md section 8). */
public final class DungeonInfo {
	public static final String DEFAULT_DIMENSION = "minecraft:overworld";
	public static final String NOT_SET = "not set";

	private DungeonInfo() {
	}

	public static List<InfoLine> describe(Dungeon dungeon) {
		return describe(dungeon, OptionalLong.empty());
	}

	public static List<InfoLine> describe(Dungeon dungeon, OptionalLong runRemainingTicks) {
		return describe(dungeon, runRemainingTicks, RoomsConfig.defaults());
	}

	/** @param runRemainingTicks time left of the Dungeon's active Run, if one is running */
	public static List<InfoLine> describe(Dungeon dungeon, OptionalLong runRemainingTicks, RoomsConfig config) {
		List<InfoLine> lines = new ArrayList<>();
		String status = status(dungeon);
		if (runRemainingTicks.isPresent()) {
			status += ", running (" + Clock.format(runRemainingTicks.getAsLong()) + " left)";
		}
		lines.add(new InfoLine("Status", status));
		List<String> missing = dungeon.missingParts(config);
		lines.add(new InfoLine("Missing", missing.isEmpty() ? "none" : String.join(", ", missing)));
		lines.add(new InfoLine("Base time", dungeon.baseTimeMinutes() + " min"));
		lines.add(new InfoLine("Max players",
				dungeon.maxPlayers().isPresent() ? Integer.toString(dungeon.maxPlayers().getAsInt()) : "none"));
		lines.add(new InfoLine("Display name", dungeon.customDisplayName().orElse(dungeon.name() + " (not set)")));
		lines.add(new InfoLine("Colour scheme", dungeon.scheme()));
		lines.add(new InfoLine("Queue Zone", describeBox(dungeon.queuePos1(), dungeon.queuePos2())));
		lines.add(new InfoLine("Start Point", describe(dungeon.start())));
		lines.add(new InfoLine("Exit Point", describe(dungeon.exit())));
		lines.add(new InfoLine("Difficulty Board", describe(dungeon.board())));
		BossPoint boss = dungeon.bossPoint();
		lines.add(new InfoLine("Boss point",
				boss == null ? NOT_SET : describe(boss.position()) + " (Trigger " + boss.trigger() + ")"));
		for (Room room : dungeon.rooms()) {
			RoomSettings settings = dungeon.room(room);
			lines.add(new InfoLine("Room " + room.number() + " " + room.displayName(),
					"Gate " + describeBox(settings.gatePos1(), settings.gatePos2())
							+ ", checkpoint " + describe(settings.checkpoint())));
			if (room == Room.RAILS) {
				lines.addAll(settings.rails().describe());
			}
			if (room == Room.BRIDGE) {
				lines.addAll(settings.bridge().describe());
			}
			if (room == Room.MAZE) {
				lines.addAll(settings.maze().describe());
			}
			lines.addAll(describeVariants(room, settings));
		}
		lines.addAll(describeTriggers(dungeon));
		return lines;
	}

	/** Whether players are let in, and why not. */
	public static String status(Dungeon dungeon) {
		if (IncompleteRooms.isConcerned(dungeon)) {
			return "open, but closed to players (incomplete)";
		}
		return dungeon.isOpen() ? "open" : "closed";
	}

	/**
	 * {@code Trigger <name>: <box>} for {@code start} (if it has spawn points or the Boss), every box Trigger and every
	 * Trigger named by a spawn point or the Boss that doesn't exist yet, each followed by its spawn points.
	 */
	private static List<InfoLine> describeTriggers(Dungeon dungeon) {
		List<InfoLine> lines = new ArrayList<>();
		List<String> used = dungeon.usedTriggers();
		if (used.contains(Trigger.START)) {
			lines.add(new InfoLine("Trigger " + Trigger.START, "fires at Run start"));
			dungeon.spawnPointsOf(Trigger.START).forEach(p -> lines.add(describe(p)));
		}
		for (Trigger trigger : dungeon.triggers()) {
			lines.add(new InfoLine("Trigger " + trigger.name(), describeBox(trigger.pos1(), trigger.pos2())));
			dungeon.spawnPointsOf(trigger.name()).forEach(p -> lines.add(describe(p)));
		}
		List<String> undefined = used.stream()
				.filter(name -> !Trigger.isStart(name) && dungeon.trigger(name).isEmpty())
				.toList();
		for (String name : undefined) {
			lines.add(new InfoLine("Trigger " + name, NOT_SET));
			dungeon.spawnPointsOf(name).forEach(p -> lines.add(describe(p)));
		}
		if (lines.isEmpty()) {
			lines.add(new InfoLine("Triggers", "none"));
		}
		return lines;
	}

	/** The Slot, if there is one, and the Variants. */
	private static List<InfoLine> describeVariants(Room room, RoomSettings settings) {
		List<InfoLine> lines = new ArrayList<>();
		BlockBox slot = settings.slot();
		if (settings.slotPos1() != null || settings.slotPos2() != null || !settings.variants().isEmpty()) {
			lines.add(new InfoLine("  Slot", describeBox(settings.slotPos1(), settings.slotPos2())
					+ (slot == null ? "" : " (" + slot.size() + ")")));
		}
		for (Variant variant : settings.variants()) {
			String state;
			if (variant.saved() == null) {
				state = "not saved";
			} else if (slot == null || !variant.saved().size().equals(slot.size())) {
				state = "saved, but is " + variant.saved().size() + " and the Slot isn't";
			} else if (!room.missingMarkers(variant.saved().markers()).isEmpty()) {
				state = "saved, but still needs: " + String.join(", ", room.missingMarkers(variant.saved().markers()));
			} else if (variant.markersChanged()) {
				state = "saved, but its markers changed: save it again";
			} else {
				state = "saved";
			}
			lines.add(new InfoLine("  Variant " + variant.name(),
					state + " (built at " + describeBox(variant.pos1(), variant.pos2()) + ")"));
		}
		return lines;
	}

	/** {@code   #2: zombie × 3 at 1 64 -2} */
	private static InfoLine describe(SpawnPoint point) {
		return new InfoLine("  #" + point.number(), describeMobs(point));
	}

	public static String describeMobs(SpawnPoint point) {
		return mobName(point.type()) + " × " + point.baseCount() + " at " + describe(point.position());
	}

	/** An entity type id without the {@code minecraft:} namespace. */
	public static String mobName(String typeId) {
		return typeId.startsWith("minecraft:") ? typeId.substring("minecraft:".length()) : typeId;
	}

	/** {@code 120 64 -40}, with {@code in <dimension>} appended outside the Overworld. */
	public static String describe(Point point) {
		return point == null ? NOT_SET : point.blockCoords() + inDimension(point.dimension());
	}

	public static String describe(BlockLocation block) {
		return block == null ? NOT_SET : block.blockCoords() + inDimension(block.dimension());
	}

	public static String describeBox(BlockBox box) {
		return describeBox(new BlockLocation(box.dimension(), box.minX(), box.minY(), box.minZ()),
				new BlockLocation(box.dimension(), box.maxX(), box.maxY(), box.maxZ()));
	}

	public static String describeBox(BlockLocation pos1, BlockLocation pos2) {
		if (pos1 == null && pos2 == null) {
			return NOT_SET;
		}
		if (pos1 == null || pos2 == null) {
			return "pos1 " + describe(pos1) + ", pos2 " + describe(pos2);
		}
		return describe(pos1) + " to " + describe(pos2);
	}

	private static String inDimension(String dimension) {
		return DEFAULT_DIMENSION.equals(dimension) ? "" : " in " + dimension;
	}
}
