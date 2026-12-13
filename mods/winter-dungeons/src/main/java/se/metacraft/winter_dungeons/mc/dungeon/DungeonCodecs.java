package se.metacraft.winter_dungeons.mc.dungeon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import se.metacraft.winter_dungeons.core.bridge.BridgeSettings;
import se.metacraft.winter_dungeons.core.dungeon.BossPoint;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.DungeonSetup;
import se.metacraft.winter_dungeons.core.dungeon.Marker;
import se.metacraft.winter_dungeons.core.dungeon.MobMarkers;
import se.metacraft.winter_dungeons.core.dungeon.SpawnPoint;
import se.metacraft.winter_dungeons.core.dungeon.Trigger;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.BoxSize;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawPlace;
import se.metacraft.winter_dungeons.core.maze.MazeEdge;
import se.metacraft.winter_dungeons.core.maze.MazeSettings;
import se.metacraft.winter_dungeons.core.rails.RailsMarkers;
import se.metacraft.winter_dungeons.core.rails.RailsSettings;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomSettings;
import se.metacraft.winter_dungeons.core.room.Variant;
import se.metacraft.winter_dungeons.core.room.VariantMarkers;
import se.metacraft.winter_dungeons.core.util.ColourSchemes;
import se.metacraft.winter_dungeons.mc.util.Codecs;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.function.Function;

import static se.metacraft.winter_dungeons.mc.util.Codecs.withDefault;

/**
 * The Dungeon files. Older files must keep loading: a key that came later is optional, and keys that are gone are
 * ignored.
 */
public final class DungeonCodecs {
	private static final int FORMAT_VERSION = 1;

	private static final Codec<Side> SIDE = Codec.STRING.comapFlatMap(key -> Side.fromKey(key).map(DataResult::success)
			.orElseGet(() -> DataResult.error(() -> "Not a direction: " + key)), Side::key);

	private static final Codec<BlockLocation> BLOCK = RecordCodecBuilder.create(i -> i.group(
			Codecs.DIMENSION.forGetter(BlockLocation::dimension),
			Codec.INT.fieldOf("x").forGetter(BlockLocation::x),
			Codec.INT.fieldOf("y").forGetter(BlockLocation::y),
			Codec.INT.fieldOf("z").forGetter(BlockLocation::z)
	).apply(i, BlockLocation::new));

	private static final Codec<Trigger> TRIGGER = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("name").forGetter(Trigger::name),
			optional(BLOCK, "pos1", Trigger::pos1),
			optional(BLOCK, "pos2", Trigger::pos2)
	).apply(i, (name, pos1, pos2) -> new Trigger(name, pos1.orElse(null), pos2.orElse(null))));

	private static final Codec<SpawnPoint> SPAWN_POINT = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("number").forGetter(SpawnPoint::number),
			Codec.STRING.fieldOf("trigger").forGetter(SpawnPoint::trigger),
			Codec.STRING.fieldOf("type").forGetter(SpawnPoint::type),
			Codec.INT.fieldOf("count").forGetter(SpawnPoint::baseCount),
			Codecs.POINT.fieldOf("pos").forGetter(SpawnPoint::position)
	).apply(i, SpawnPoint::new));

	private static final Codec<BossPoint> BOSS = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("trigger").forGetter(BossPoint::trigger),
			Codecs.POINT.fieldOf("pos").forGetter(BossPoint::position)
	).apply(i, BossPoint::new));

	private static final Codec<Marker> MARKER = RecordCodecBuilder.<Marker>create(i -> i.group(
			Codec.STRING.fieldOf("kind").forGetter(Marker::kind),
			optional(Codecs.POINT, "point", Marker::point),
			optional(BLOCK, "pos1", Marker::pos1),
			optional(BLOCK, "pos2", Marker::pos2),
			Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("data", Map.of())
					.forGetter(marker -> new TreeMap<>(marker.data()))
	).apply(i, (kind, point, pos1, pos2, data) -> new Marker(kind, point.orElse(null), pos1.orElse(null),
			pos2.orElse(null), data))).validate(DungeonCodecs::check);

	private static final MapCodec<VariantMarkers> MARKERS = withDefault(MARKER.listOf(), "markers", List.of())
			.xmap(VariantMarkers::new, VariantMarkers::all);

	private static final MapCodec<BoxSize> SIZE = RecordCodecBuilder.mapCodec(i -> i.group(
			Codec.INT.fieldOf("sizeX").forGetter(BoxSize::x),
			Codec.INT.fieldOf("sizeY").forGetter(BoxSize::y),
			Codec.INT.fieldOf("sizeZ").forGetter(BoxSize::z)
	).apply(i, BoxSize::new));

	private static final Codec<Variant.Saved> SAVED_VARIANT = RecordCodecBuilder.create(i -> i.group(
			SIZE.forGetter(Variant.Saved::size),
			MARKERS.forGetter(Variant.Saved::markers),
			Codec.LONG.fieldOf("savedAt").forGetter(Variant.Saved::savedAt)
	).apply(i, Variant.Saved::new));

	private static final Codec<Variant> VARIANT = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("name").forGetter(Variant::name),
			optional(BLOCK, "pos1", Variant::pos1),
			optional(BLOCK, "pos2", Variant::pos2),
			MARKERS.forGetter(Variant::markers),
			optional(SAVED_VARIANT, "saved", Variant::saved)
	).apply(i, (name, pos1, pos2, markers, saved) -> new Variant(name, pos1.orElse(null), pos2.orElse(null), markers,
			saved.orElse(null))));

	private static final Codec<RailsSettings> RAILS = RecordCodecBuilder.create(i -> i.group(
			optional(BLOCK, "areaPos1", RailsSettings::areaPos1),
			optional(BLOCK, "areaPos2", RailsSettings::areaPos2),
			MARKERS.forGetter(RailsSettings::markers)
	).apply(i, (pos1, pos2, markers) -> new RailsSettings(pos1.orElse(null), pos2.orElse(null), markers)));

	private static final Codec<JigsawPlace> JIGSAW = RecordCodecBuilder.create(i -> i.group(
			Codecs.DIMENSION.forGetter(JigsawPlace::dimension),
			Codec.INT.fieldOf("x").forGetter(JigsawPlace::x),
			Codec.INT.fieldOf("y").forGetter(JigsawPlace::y),
			Codec.INT.fieldOf("z").forGetter(JigsawPlace::z),
			SIDE.fieldOf("facing").forGetter(JigsawPlace::facing)
	).apply(i, JigsawPlace::new));

	/** Keys in JSON are text. */
	private static final Codec<Integer> SNOWMAN = Codec.STRING.comapFlatMap(DungeonCodecs::snowman, String::valueOf);

	private static final Codec<BridgeSettings> BRIDGE = RecordCodecBuilder.create(i -> i.group(
			withDefault(Codec.unboundedMap(SNOWMAN, Codecs.POINT), "snowmen", Map.of())
					.forGetter(bridge -> new TreeMap<>(bridge.snowmen())),
			optional(BLOCK, "farPos1", BridgeSettings::farPos1),
			optional(BLOCK, "farPos2", BridgeSettings::farPos2),
			optional(BLOCK, "boundsPos1", BridgeSettings::boundsPos1),
			optional(BLOCK, "boundsPos2", BridgeSettings::boundsPos2),
			withDefault(JIGSAW.listOf(), "jigsaws", List.of()).forGetter(BridgeSettings::jigsaws),
			optional(JIGSAW, "finalJigsaw", BridgeSettings::finalJigsaw),
			withDefault(Codecs.POINT.listOf(), "presents", List.of()).forGetter(BridgeSettings::presents)
	).apply(i, (snowmen, farPos1, farPos2, boundsPos1, boundsPos2, jigsaws, finalJigsaw, presents) -> new BridgeSettings(
			snowmen, farPos1.orElse(null), farPos2.orElse(null), boundsPos1.orElse(null), boundsPos2.orElse(null), jigsaws,
			finalJigsaw.orElse(null), presents)));

	private static final Codec<MazeEdge> EDGE = RecordCodecBuilder.create(i -> i.group(
			SIDE.fieldOf("side").forGetter(MazeEdge::side),
			Codec.INT.fieldOf("index").forGetter(MazeEdge::index)
	).apply(i, MazeEdge::new));

	private static final Codec<MazeSettings.MobEntry> MAZE_MOB = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("type").forGetter(MazeSettings.MobEntry::type),
			withDefault(Codec.INT, "weight", 1)
					.xmap(weight -> Math.clamp(weight, 1, MazeSettings.MOST_MOB_WEIGHT), weight -> weight)
					.forGetter(MazeSettings.MobEntry::weight)
	).apply(i, MazeSettings.MobEntry::new));

	/** Mazes of the time before the user's pieces (box, starter room, palettes, trees) only keep their mobs. */
	private static final Codec<MazeSettings> MAZE = RecordCodecBuilder.create(i -> i.group(
			optional(BLOCK, "corner", MazeSettings::corner),
			edge("starter", MazeSettings::starter),
			edge("exit", MazeSettings::exit),
			withDefault(MAZE_MOB.listOf(), "mobs", List.of()).forGetter(MazeSettings::mobs),
			withDefault(Codec.INT, "mobCount", MazeSettings.DEFAULT_MOB_COUNT)
					.xmap(count -> Math.clamp(count, 0, MazeSettings.MOST_MOBS), count -> count).forGetter(MazeSettings::mobCount),
			withDefault(Codec.BOOL, "arena", false).forGetter(MazeSettings::arena)
	).apply(i, (corner, starter, exit, mobs, mobCount, arena) -> new MazeSettings(corner.orElse(null),
			starter.orElse(null), exit.orElse(null), mobs, mobCount, arena)));

	private static final Codec<RoomSettings> ROOM = RecordCodecBuilder.create(i -> i.group(
			optional(BLOCK, "gatePos1", RoomSettings::gatePos1),
			optional(BLOCK, "gatePos2", RoomSettings::gatePos2),
			optional(Codecs.POINT, "checkpoint", RoomSettings::checkpoint),
			optional(BLOCK, "slotPos1", RoomSettings::slotPos1),
			optional(BLOCK, "slotPos2", RoomSettings::slotPos2),
			withDefault(VARIANT.listOf(), "variants", List.of()).forGetter(RoomSettings::variants),
			// Only in the Room that has it.
			BRIDGE.optionalFieldOf("bridge", BridgeSettings.NONE).forGetter(RoomSettings::bridge),
			MAZE.optionalFieldOf("maze", MazeSettings.NONE).forGetter(RoomSettings::maze),
			RAILS.optionalFieldOf("rails", RailsSettings.NONE).forGetter(RoomSettings::rails)
	).apply(i, (gatePos1, gatePos2, checkpoint, slotPos1, slotPos2, variants, bridge, maze, rails) -> new RoomSettings(
			gatePos1.orElse(null), gatePos2.orElse(null), checkpoint.orElse(null), slotPos1.orElse(null),
			slotPos2.orElse(null), variants, bridge, maze, rails)));

	/** One key per Room, so that a Room there no longer is gets ignored. */
	private static final Codec<Map<Room, RoomSettings>> ROOMS = RecordCodecBuilder.create(i -> i.group(
			optional(ROOM, Room.RAILS.key(), rooms -> rooms.get(Room.RAILS)),
			optional(ROOM, Room.BRIDGE.key(), rooms -> rooms.get(Room.BRIDGE)),
			optional(ROOM, Room.MAZE.key(), rooms -> rooms.get(Room.MAZE))
	).apply(i, DungeonCodecs::rooms));

	private static final Codec<DungeonSetup> SETUP = RecordCodecBuilder.create(i -> i.group(
			withDefault(Codec.INT, "formatVersion", FORMAT_VERSION).forGetter(setup -> FORMAT_VERSION),
			Codec.STRING.fieldOf("name").forGetter(DungeonSetup::name),
			withDefault(Codec.BOOL, "open", false).forGetter(DungeonSetup::open),
			withDefault(Codec.INT, "baseTimeMinutes", Dungeon.DEFAULT_BASE_TIME_MINUTES)
					.forGetter(DungeonSetup::baseTimeMinutes),
			Codec.INT.optionalFieldOf("maxPlayers").xmap(DungeonCodecs::optionalInt, DungeonCodecs::boxed)
					.forGetter(DungeonSetup::maxPlayers),
			withDefault(Codec.STRING, "scheme", ColourSchemes.DEFAULT).forGetter(DungeonSetup::scheme),
			Codec.STRING.optionalFieldOf("displayName").forGetter(DungeonSetup::displayName),
			optional(BLOCK, "queuePos1", DungeonSetup::queuePos1),
			optional(BLOCK, "queuePos2", DungeonSetup::queuePos2),
			optional(Codecs.POINT, "start", DungeonSetup::start),
			optional(Codecs.POINT, "exit", DungeonSetup::exit),
			optional(BLOCK, "board", DungeonSetup::board),
			withDefault(TRIGGER.listOf(), "triggers", List.of()).forGetter(DungeonSetup::triggers),
			withDefault(SPAWN_POINT.listOf(), "spawnPoints", List.of()).forGetter(DungeonSetup::spawnPoints),
			optional(BOSS, "boss", DungeonSetup::boss),
			withDefault(ROOMS, "rooms", Map.of()).forGetter(DungeonSetup::rooms)
	).apply(i, (version, name, open, baseTimeMinutes, maxPlayers, scheme, displayName, queuePos1, queuePos2, start, exit,
			board, triggers, spawnPoints, boss, rooms) -> new DungeonSetup(name, open, baseTimeMinutes, maxPlayers, scheme,
			displayName, queuePos1.orElse(null), queuePos2.orElse(null), start.orElse(null), exit.orElse(null),
			board.orElse(null), triggers, spawnPoints, boss.orElse(null), rooms)));

	public static final Codec<Dungeon> DUNGEON = SETUP.comapFlatMap(DungeonCodecs::restore, Dungeon::setup);

	private DungeonCodecs() {
	}

	/** Left out while it is {@code null}. An {@link Optional}, since codecs can't handle {@code null}. */
	private static <O, T> RecordCodecBuilder<O, Optional<T>> optional(Codec<T> codec, String key, Function<O, T> getter) {
		return codec.optionalFieldOf(key).forGetter(owner -> Optional.ofNullable(getter.apply(owner)));
	}

	/** One that can't be read is unset. */
	private static RecordCodecBuilder<MazeSettings, Optional<MazeEdge>> edge(String key,
			Function<MazeSettings, MazeEdge> getter) {
		return EDGE.lenientOptionalFieldOf(key).forGetter(maze -> Optional.ofNullable(getter.apply(maze)));
	}

	private static DataResult<Marker> check(Marker marker) {
		String problem = RailsMarkers.problem(marker) + MobMarkers.problem(marker);
		return problem.isEmpty() ? DataResult.success(marker)
				: DataResult.error(() -> "A marker \"" + marker.kind() + "\" " + problem);
	}

	private static DataResult<Integer> snowman(String key) {
		for (int number = 1; number <= BridgeSettings.SNOWMEN; number++) {
			if (key.equals(String.valueOf(number))) {
				return DataResult.success(number);
			}
		}
		return DataResult.error(() -> "The Bridge has snowmen 1 to " + BridgeSettings.SNOWMEN + ", not " + key);
	}

	private static OptionalInt optionalInt(Optional<Integer> value) {
		return value.map(OptionalInt::of).orElse(OptionalInt.empty());
	}

	private static Optional<Integer> boxed(OptionalInt value) {
		return value.isPresent() ? Optional.of(value.getAsInt()) : Optional.empty();
	}

	private static Map<Room, RoomSettings> rooms(Optional<RoomSettings> rails, Optional<RoomSettings> bridge,
			Optional<RoomSettings> maze) {
		Map<Room, RoomSettings> rooms = new EnumMap<>(Room.class);
		rails.ifPresent(settings -> rooms.put(Room.RAILS, settings));
		bridge.ifPresent(settings -> rooms.put(Room.BRIDGE, settings));
		maze.ifPresent(settings -> rooms.put(Room.MAZE, settings));
		return rooms;
	}

	private static DataResult<Dungeon> restore(DungeonSetup setup) {
		try {
			return DataResult.success(Dungeon.restore(setup));
		} catch (DungeonException e) {
			return DataResult.error(e::getMessage);
		}
	}
}
