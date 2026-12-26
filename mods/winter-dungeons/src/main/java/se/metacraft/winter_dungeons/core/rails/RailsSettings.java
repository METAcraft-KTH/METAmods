package se.metacraft.winter_dungeons.core.rails;

import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.room.PlacedVariant;
import se.metacraft.winter_dungeons.core.room.RoomSettings;
import se.metacraft.winter_dungeons.core.room.VariantMarkers;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.InfoLine;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What only Room 1 needs (SPEC.md section 16): the area that is built anew before each Run, with a village of the
 * user's pieces in it, and where the cart goes (its markers, where they are in the world: cart start, stations, gate
 * end, entrance; {@link RailsMarkers}). Rails can be laid anywhere in the area. Unset parts are {@code null}.
 * Immutable; change it through {@link Dungeon}.
 */
public record RailsSettings(BlockLocation areaPos1, BlockLocation areaPos2, VariantMarkers markers) {
	public static final RailsSettings NONE = new RailsSettings(null, null, VariantMarkers.NONE);

	public RailsSettings {
		markers = markers == null ? VariantMarkers.NONE : markers;
	}

	/** {@code null} unless both corners are set in the same dimension. */
	public BlockBox area() {
		return BlockBox.of(areaPos1, areaPos2);
	}

	/** What is still missing, e.g. {@code area}. */
	public List<String> missing() {
		List<String> missing = new ArrayList<>();
		BlockBox area = area();
		if (area == null) {
			missing.add("area");
		} else if (area.volume() > RoomSettings.MAX_SLOT_BLOCKS) {
			missing.add("area of at most " + RoomSettings.MAX_SLOT_BLOCKS + " blocks (it has " + area.volume() + ")");
		}
		missing.addAll(RailsMarkers.missing(markers));
		if (area != null) {
			markers.outside(area).ifPresent(m -> missing.add(m.kind() + " in the area"));
		}
		return missing;
	}

	/** The marked places as the Run gets them; empty unless all is set. */
	public Optional<PlacedVariant> placed() {
		return missing().isEmpty() ? Optional.of(new PlacedVariant("village", area(), markers)) : Optional.empty();
	}

	/** For {@code info}. */
	public List<InfoLine> describe() {
		List<InfoLine> lines = new ArrayList<>();
		lines.add(new InfoLine("  Area", DungeonInfo.describeBox(areaPos1, areaPos2)));
		lines.addAll(RailsMarkers.describe(markers));
		return lines;
	}

	public RailsSettings withAreaPos1(BlockLocation corner) {
		return new RailsSettings(corner, areaPos2, markers);
	}

	public RailsSettings withAreaPos2(BlockLocation corner) {
		return new RailsSettings(areaPos1, corner, markers);
	}

	public RailsSettings withMarkers(VariantMarkers changed) {
		return new RailsSettings(areaPos1, areaPos2, changed);
	}
}
