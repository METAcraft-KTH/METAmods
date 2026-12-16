package se.metacraft.winter_dungeons.core.dungeon;

import se.metacraft.winter_dungeons.core.room.VariantMarkers;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.InfoLine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Triggers and spawn points saved with a Variant (SPEC.md section 16): like those of the Dungeon, but only there while
 * a Run has that Variant. A spawn point's Trigger is one of its Variant, or {@code start}.
 */
public final class MobMarkers {
	public static final String TRIGGER = "trigger";
	public static final String SPAWN_POINT = "spawn point";
	private static final String NAME = "name";
	private static final String TYPE = "type";
	private static final String COUNT = "count";

	private MobMarkers() {
	}

	/** What makes one of these markers unusable, e.g. after an edit by hand; empty if nothing. */
	public static String problem(Marker marker) {
		Map<String, String> data = marker.data();
		if (marker.kind().equals(TRIGGER)) {
			return data.containsKey(NAME) ? "" : "needs a name";
		}
		if (marker.kind().equals(SPAWN_POINT)) {
			return marker.point() != null && data.containsKey(TRIGGER) && data.containsKey(TYPE)
					&& data.getOrDefault(COUNT, "").matches("[1-9][0-9]{0,3}") ? ""
					: "needs a point, a trigger, a type and a count of 1 to 9999";
		}
		return "";
	}

	/** In the order they were created; {@code start} isn't listed. */
	public static List<Trigger> triggers(VariantMarkers markers) {
		return markers.of(TRIGGER).stream().map(m -> new Trigger(m.data().get(NAME), m.pos1(), m.pos2())).toList();
	}

	/** Numbered from 1, with their Trigger spelled as it was created. */
	public static List<SpawnPoint> spawnPoints(VariantMarkers markers) {
		List<Trigger> triggers = triggers(markers);
		List<SpawnPoint> points = new ArrayList<>();
		for (Marker marker : markers.of(SPAWN_POINT)) {
			String named = marker.data().get(TRIGGER);
			String trigger = Trigger.isStart(named) ? Trigger.START : triggers.stream().map(Trigger::name)
					.filter(named::equalsIgnoreCase).findFirst().orElse(named);
			points.add(new SpawnPoint(points.size() + 1, trigger, marker.data().get(TYPE),
					Integer.parseInt(marker.data().get(COUNT)), marker.point()));
		}
		return points;
	}

	/** The Triggers spawn points use that have no box. */
	public static List<String> missing(VariantMarkers markers) {
		Map<String, String> missing = new LinkedHashMap<>();
		for (SpawnPoint point : spawnPoints(markers)) {
			boolean has = Trigger.isStart(point.trigger()) || triggers(markers).stream()
					.anyMatch(t -> t.name().equals(point.trigger()) && t.box() != null);
			if (!has) {
				missing.putIfAbsent(Trigger.key(point.trigger()), "Trigger " + point.trigger());
			}
		}
		return List.copyOf(missing.values());
	}

	/** For {@code info}: each Trigger with its spawn points. */
	public static List<InfoLine> describe(VariantMarkers markers) {
		List<SpawnPoint> points = spawnPoints(markers);
		Map<String, String> boxes = new LinkedHashMap<>();
		if (points.stream().anyMatch(p -> Trigger.isStart(p.trigger()))) {
			boxes.put(Trigger.START, "fires at Run start");
		}
		triggers(markers).forEach(t -> boxes.put(t.name(), DungeonInfo.describeBox(t.pos1(), t.pos2())));
		points.forEach(p -> boxes.putIfAbsent(p.trigger(), DungeonInfo.NOT_SET));
		List<InfoLine> lines = new ArrayList<>();
		boxes.forEach((trigger, box) -> {
			lines.add(new InfoLine("    Trigger " + trigger, box));
			points.stream().filter(p -> p.trigger().equals(trigger))
					.forEach(p -> lines.add(new InfoLine("      #" + p.number(), DungeonInfo.describeMobs(p))));
		});
		return lines;
	}
}
