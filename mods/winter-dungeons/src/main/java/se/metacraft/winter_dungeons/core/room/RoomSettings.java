package se.metacraft.winter_dungeons.core.room;

import se.metacraft.winter_dungeons.core.bridge.BridgeSettings;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.maze.MazeSettings;
import se.metacraft.winter_dungeons.core.rails.RailsSettings;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * What an admin set up for one Room of a Dungeon (SPEC.md section 16). Unset parts are {@code null}.
 * Immutable; change it through {@link Dungeon}.
 *
 * @param checkpoint where leaving the Room's course sends a Participant, and where Run items return to
 * @param variants   sorted by name ignoring case
 * @param bridge     only used by {@link Room#BRIDGE}
 * @param maze       only used by {@link Room#MAZE}
 * @param rails      only used by {@link Room#RAILS}
 */
public record RoomSettings(BlockLocation gatePos1, BlockLocation gatePos2, Point checkpoint, BlockLocation slotPos1,
		BlockLocation slotPos2, List<Variant> variants, BridgeSettings bridge, MazeSettings maze, RailsSettings rails) {
	/** Nothing set: the Dungeon doesn't have this Room. */
	public static final RoomSettings NONE = new RoomSettings(null, null, null);
	/** The biggest Gate, in blocks (like vanilla {@code /fill}): it opens within one tick. */
	public static final int MAX_GATE_BLOCKS = 32768;
	/** The biggest Slot or Variant, in blocks. */
	public static final int MAX_SLOT_BLOCKS = 1_000_000;

	public RoomSettings {
		variants = variants.stream().sorted(Comparator.comparing(v -> v.name().toLowerCase(Locale.ROOT))).toList();
	}

	/** Without Slot, Variants and anything only one Room has. */
	public RoomSettings(BlockLocation gatePos1, BlockLocation gatePos2, Point checkpoint) {
		this(gatePos1, gatePos2, checkpoint, null, null, List.of(), BridgeSettings.NONE, MazeSettings.NONE, RailsSettings.NONE);
	}

	/** The blocks removed when the Room is cleared, or {@code null} unless both corners are set in the same dimension. */
	public BlockBox gate() {
		return BlockBox.of(gatePos1, gatePos2);
	}

	/** Where a Variant is pasted before each Run, or {@code null} unless both corners are set in the same dimension. */
	public BlockBox slot() {
		return BlockBox.of(slotPos1, slotPos2);
	}

	public Optional<Variant> variant(String name) {
		return variants.stream().filter(v -> v.isCalled(name)).findFirst();
	}

	/** The saved Variants of the Slot's size that have every marker the Room needs. */
	public List<String> usableVariants(Room room) {
		return variants.stream().map(Variant::name).filter(name -> choice(room, name).isPresent()).toList();
	}

	/** Empty if the Variant can't be used. */
	public Optional<VariantChoice> choice(Room room, String variant) {
		BlockBox slot = slot();
		return variant(variant).filter(v -> slot != null && v.saved() != null && v.saved().size().equals(slot.size())
						&& room.missingMarkers(v.saved().markers()).isEmpty())
				.map(v -> new VariantChoice(v.name(), slot, v.saved().savedAt()));
	}

	/** The saved Variant as it is once pasted. Empty if it can't be used. */
	public Optional<PlacedVariant> placed(Room room, String variant) {
		return choice(room, variant).map(choice -> new PlacedVariant(choice.variant(), choice.slot(),
				variant(variant).orElseThrow().saved().markers().in(choice.slot())));
	}

	/** The parts that still have to be set, e.g. {@code Gate}. A Room with a Slot or a Variant needs both. */
	public List<String> missing(Room room) {
		List<String> missing = new ArrayList<>();
		if (gate() == null) {
			missing.add("Gate");
		}
		if (checkpoint == null) {
			missing.add("checkpoint");
		}
		if (slot() == null && (slotPos1 != null || slotPos2 != null || !variants.isEmpty())) {
			missing.add("Slot");
		}
		if (slot() != null && usableVariants(room).isEmpty()) {
			missing.add("Variant");
		}
		if (room == Room.RAILS) {
			missing.addAll(rails.missing());
		}
		if (room == Room.BRIDGE) {
			missing.addAll(bridge.missing());
		}
		if (room == Room.MAZE) {
			missing.addAll(maze.missing(gate(), checkpoint));
		}
		return missing;
	}

	public boolean isComplete(Room room) {
		return missing(room).isEmpty();
	}

	public RoomSettings withGatePos1(BlockLocation corner) {
		return new RoomSettings(corner, gatePos2, checkpoint, slotPos1, slotPos2, variants, bridge, maze, rails);
	}

	public RoomSettings withGatePos2(BlockLocation corner) {
		return new RoomSettings(gatePos1, corner, checkpoint, slotPos1, slotPos2, variants, bridge, maze, rails);
	}

	public RoomSettings withCheckpoint(Point point) {
		return new RoomSettings(gatePos1, gatePos2, point, slotPos1, slotPos2, variants, bridge, maze, rails);
	}

	public RoomSettings withSlotPos1(BlockLocation corner) {
		return new RoomSettings(gatePos1, gatePos2, checkpoint, corner, slotPos2, variants, bridge, maze, rails);
	}

	public RoomSettings withSlotPos2(BlockLocation corner) {
		return new RoomSettings(gatePos1, gatePos2, checkpoint, slotPos1, corner, variants, bridge, maze, rails);
	}

	/** Adds the Variant, or replaces the one of its name. */
	public RoomSettings with(Variant variant) {
		List<Variant> changed = new ArrayList<>(without(variant.name()).variants);
		changed.add(variant);
		return new RoomSettings(gatePos1, gatePos2, checkpoint, slotPos1, slotPos2, changed, bridge, maze, rails);
	}

	public RoomSettings without(String variant) {
		return new RoomSettings(gatePos1, gatePos2, checkpoint, slotPos1, slotPos2,
				variants.stream().filter(v -> !v.isCalled(variant)).toList(), bridge, maze, rails);
	}

	public RoomSettings with(BridgeSettings changed) {
		return new RoomSettings(gatePos1, gatePos2, checkpoint, slotPos1, slotPos2, variants, changed, maze, rails);
	}

	public RoomSettings with(RailsSettings changed) {
		return new RoomSettings(gatePos1, gatePos2, checkpoint, slotPos1, slotPos2, variants, bridge, maze, changed);
	}

	public RoomSettings with(MazeSettings changed) {
		return new RoomSettings(gatePos1, gatePos2, checkpoint, slotPos1, slotPos2, variants, bridge, changed, rails);
	}
}
