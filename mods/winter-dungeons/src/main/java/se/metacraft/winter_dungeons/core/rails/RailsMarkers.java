package se.metacraft.winter_dungeons.core.rails;

import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.Marker;
import se.metacraft.winter_dungeons.core.dungeon.MobMarkers;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.room.VariantMarkers;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.InfoLine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The markers of Room 1 (SPEC.md section 16), where they are in the world: where the cart starts, the stations in
 * order and the gate end (each the block a rail lies in), and the entrance. Its mobs are {@link MobMarkers}. Changes
 * return new markers.
 */
public final class RailsMarkers {
	public static final String CART_START = "cart start";
	public static final String STATION = "station";
	public static final String GATE_END = "gate end";
	public static final String ENTRANCE = "entrance";
	private static final String FACING = "facing";

	private RailsMarkers() {
	}

	/** @param facing the way the cart goes if it can go several */
	public static VariantMarkers cartStart(VariantMarkers markers, BlockLocation block, Side facing) {
		return markers.changed(CART_START, 0, m -> m.withPos1(block).withPos2(block).with(FACING, facing.key()));
	}

	/** @param number from 1; one above the last adds a station */
	public static VariantMarkers station(VariantMarkers markers, int number, BlockLocation block) throws DungeonException {
		int count = markers.of(STATION).size();
		if (number < 1 || number > count + 1) {
			throw new DungeonException("The next new station is " + (count + 1));
		}
		return setStation(markers, number - 1, block);
	}

	/** After the last one. */
	public static VariantMarkers addStation(VariantMarkers markers, BlockLocation block) {
		return setStation(markers, markers.of(STATION).size(), block);
	}

	private static VariantMarkers setStation(VariantMarkers markers, int index, BlockLocation block) {
		return markers.changed(STATION, index, m -> m.withPos1(block).withPos2(block));
	}

	/** The later stations move up. */
	public static VariantMarkers removeStation(VariantMarkers markers, int number) throws DungeonException {
		return markers.withoutNumber(STATION, number);
	}

	public static VariantMarkers gateEnd(VariantMarkers markers, BlockLocation block) {
		return markers.changed(GATE_END, 0, m -> m.withPos1(block).withPos2(block));
	}

	/** Where players come in: chests lie where one can walk to from here. */
	public static VariantMarkers entrance(VariantMarkers markers, Point point) {
		return markers.changed(ENTRANCE, 0, m -> m.withPoint(point));
	}

	/** Everything the cart goes to, in order: cart start, stations, gate end. Those not set are left out. */
	public static List<BlockLocation> stops(VariantMarkers markers) {
		return stopMarkers(markers).stream().map(Marker::pos1).toList();
	}

	/** What the {@link #stops} are called, e.g. {@code station 2}. */
	public static List<String> stopNames(VariantMarkers markers) {
		List<String> names = new ArrayList<>();
		int stations = 0;
		for (Marker marker : stopMarkers(markers)) {
			names.add(marker.kind().equals(STATION) ? STATION + " " + ++stations : marker.kind());
		}
		return names;
	}

	private static List<Marker> stopMarkers(VariantMarkers markers) {
		List<Marker> stops = new ArrayList<>(markers.of(CART_START));
		stops.addAll(markers.of(STATION));
		stops.addAll(markers.of(GATE_END));
		return stops;
	}

	/** What makes one of these markers unusable, e.g. after an edit by hand; empty if nothing. */
	public static String problem(Marker marker) {
		return switch (marker.kind()) {
			case CART_START -> marker.pos1() == null || Side.fromKey(marker.data().getOrDefault(FACING, "")).isEmpty()
					? "needs pos1 and a facing" : "";
			case STATION, GATE_END -> marker.pos1() == null ? "needs pos1" : "";
			case ENTRANCE -> marker.point() == null ? "needs a point" : "";
			default -> "";
		};
	}

	public static Side facing(VariantMarkers markers) {
		return Side.fromKey(markers.first(CART_START).orElseThrow().data().get(FACING)).orElseThrow();
	}

	public static Point entrance(VariantMarkers markers) {
		return markers.first(ENTRANCE).orElseThrow().point();
	}

	public static java.util.Optional<Point> entranceIfSet(VariantMarkers markers) {
		return markers.first(ENTRANCE).map(Marker::point);
	}

	/** What a Variant with these markers still needs to be usable. Empty if nothing. */
	static List<String> missing(VariantMarkers markers) {
		List<String> missing = new ArrayList<>();
		for (String kind : List.of(CART_START, GATE_END, ENTRANCE)) {
			if (markers.first(kind).isEmpty()) {
				missing.add(kind);
			}
		}
		List<BlockLocation> stops = stops(markers);
		Set<BlockLocation> seen = new HashSet<>();
		for (int i = 0; i < stops.size(); i++) {
			if (!seen.add(stops.get(i))) {
				missing.add(stopNames(markers).get(i) + " in a place of its own");
			}
		}
		missing.addAll(MobMarkers.missing(markers));
		return missing;
	}

	/** For {@code info}. */
	static List<InfoLine> describe(VariantMarkers markers) {
		List<InfoLine> lines = new ArrayList<>();
		List<BlockLocation> stops = stops(markers);
		List<String> names = stopNames(markers);
		for (int i = 0; i < stops.size(); i++) {
			String name = names.get(i);
			lines.add(new InfoLine("    " + Character.toUpperCase(name.charAt(0)) + name.substring(1),
					DungeonInfo.describe(stops.get(i))
							+ (name.equals(CART_START) ? ", facing " + facing(markers).key() : "")));
		}
		markers.first(ENTRANCE).ifPresent(e -> lines.add(new InfoLine("    Entrance", DungeonInfo.describe(e.point()))));
		lines.addAll(MobMarkers.describe(markers));
		return lines;
	}
}
