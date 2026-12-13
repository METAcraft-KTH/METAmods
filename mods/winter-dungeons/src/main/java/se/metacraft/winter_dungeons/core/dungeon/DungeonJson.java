package se.metacraft.winter_dungeons.core.dungeon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import se.metacraft.winter_dungeons.core.bridge.BridgeSettings;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.BoxSize;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawPlace;
import se.metacraft.winter_dungeons.core.maze.MazeEdge;
import se.metacraft.winter_dungeons.core.maze.MazeSettings;
import se.metacraft.winter_dungeons.core.rails.RailsSettings;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomSettings;
import se.metacraft.winter_dungeons.core.room.Variant;
import se.metacraft.winter_dungeons.core.room.VariantMarkers;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;

/** Converts a Dungeon's setup to and from the JSON stored in {@code <world>/dungeons/<name>.json}. */
public final class DungeonJson {
	static final int FORMAT_VERSION = 1;

	private DungeonJson() {
	}

	public static JsonObject toJson(Dungeon dungeon) {
		JsonObject json = new JsonObject();
		json.addProperty("formatVersion", FORMAT_VERSION);
		json.addProperty("name", dungeon.name());
		json.addProperty("open", dungeon.isOpen());
		json.addProperty("baseTimeMinutes", dungeon.baseTimeMinutes());
		if (dungeon.maxPlayers().isPresent()) {
			json.addProperty("maxPlayers", dungeon.maxPlayers().getAsInt());
		} else {
			json.add("maxPlayers", JsonNull.INSTANCE);
		}
		json.addProperty("scheme", dungeon.scheme());
		dungeon.customDisplayName().ifPresent(text -> json.addProperty("displayName", text));
		json.add("queuePos1", toJson(dungeon.queuePos1()));
		json.add("queuePos2", toJson(dungeon.queuePos2()));
		json.add("start", toJson(dungeon.start()));
		json.add("exit", toJson(dungeon.exit()));
		json.add("board", toJson(dungeon.board()));
		JsonArray triggers = new JsonArray();
		for (Trigger trigger : dungeon.triggers()) {
			JsonObject t = new JsonObject();
			t.addProperty("name", trigger.name());
			t.add("pos1", toJson(trigger.pos1()));
			t.add("pos2", toJson(trigger.pos2()));
			triggers.add(t);
		}
		json.add("triggers", triggers);
		JsonArray spawnPoints = new JsonArray();
		for (SpawnPoint point : dungeon.spawnPoints()) {
			JsonObject p = new JsonObject();
			p.addProperty("number", point.number());
			p.addProperty("trigger", point.trigger());
			p.addProperty("type", point.type());
			p.addProperty("count", point.baseCount());
			p.add("pos", toJson(point.position()));
			spawnPoints.add(p);
		}
		json.add("spawnPoints", spawnPoints);
		BossPoint boss = dungeon.bossPoint();
		if (boss == null) {
			json.add("boss", JsonNull.INSTANCE);
		} else {
			JsonObject b = new JsonObject();
			b.addProperty("trigger", boss.trigger());
			b.add("pos", toJson(boss.position()));
			json.add("boss", b);
		}
		JsonObject rooms = new JsonObject();
		for (Room room : dungeon.rooms()) {
			RoomSettings settings = dungeon.room(room);
			JsonObject r = new JsonObject();
			r.add("gatePos1", toJson(settings.gatePos1()));
			r.add("gatePos2", toJson(settings.gatePos2()));
			r.add("checkpoint", toJson(settings.checkpoint()));
			r.add("slotPos1", toJson(settings.slotPos1()));
			r.add("slotPos2", toJson(settings.slotPos2()));
			JsonArray variants = new JsonArray();
			settings.variants().forEach(variant -> variants.add(toJson(variant)));
			r.add("variants", variants);
			if (room == Room.RAILS) {
				JsonObject rails = new JsonObject();
				rails.add("areaPos1", toJson(settings.rails().areaPos1()));
				rails.add("areaPos2", toJson(settings.rails().areaPos2()));
				rails.add("markers", toJson(settings.rails().markers()));
				r.add("rails", rails);
			}
			if (room == Room.BRIDGE) {
				r.add("bridge", toJson(settings.bridge()));
			}
			if (room == Room.MAZE) {
				r.add("maze", toJson(settings.maze()));
			}
			rooms.add(room.key(), r);
		}
		json.add("rooms", rooms);
		return json;
	}

	public static Dungeon fromJson(JsonObject json) throws DungeonException {
		Dungeon dungeon = new Dungeon(json.get("name").getAsString());
		dungeon.restoreOpen(json.has("open") && json.get("open").getAsBoolean());
		if (json.has("baseTimeMinutes")) {
			dungeon.setBaseTimeMinutes(json.get("baseTimeMinutes").getAsInt());
		}
		dungeon.setMaxPlayers(isSet(json, "maxPlayers")
				? OptionalInt.of(json.get("maxPlayers").getAsInt()) : OptionalInt.empty());
		if (isSet(json, "scheme")) {
			dungeon.restoreScheme(json.get("scheme").getAsString());
		}
		if (isSet(json, "displayName")) {
			dungeon.setDisplayName(json.get("displayName").getAsString());
		}
		dungeon.setQueuePos1(blockLocation(json, "queuePos1"));
		dungeon.setQueuePos2(blockLocation(json, "queuePos2"));
		dungeon.setStart(point(json, "start"));
		dungeon.setExit(point(json, "exit"));
		dungeon.setBoard(blockLocation(json, "board"));
		if (isSet(json, "triggers")) {
			for (JsonElement element : json.getAsJsonArray("triggers")) {
				JsonObject t = element.getAsJsonObject();
				dungeon.restoreTrigger(new Trigger(t.get("name").getAsString(), blockLocation(t, "pos1"),
						blockLocation(t, "pos2")));
			}
		}
		if (isSet(json, "spawnPoints")) {
			for (JsonElement element : json.getAsJsonArray("spawnPoints")) {
				JsonObject p = element.getAsJsonObject();
				dungeon.restoreSpawnPoint(new SpawnPoint(p.get("number").getAsInt(), p.get("trigger").getAsString(),
						p.get("type").getAsString(), p.get("count").getAsInt(), point(p, "pos")));
			}
		}
		if (isSet(json, "boss")) {
			JsonObject b = json.getAsJsonObject("boss");
			dungeon.restoreBossPoint(new BossPoint(b.get("trigger").getAsString(), point(b, "pos")));
		}
		if (isSet(json, "rooms")) {
			JsonObject rooms = json.getAsJsonObject("rooms");
			for (Room room : Room.values()) {
				if (isSet(rooms, room.key())) {
					JsonObject r = rooms.getAsJsonObject(room.key());
					dungeon.restoreRoom(room, new RoomSettings(blockLocation(r, "gatePos1"),
							blockLocation(r, "gatePos2"), point(r, "checkpoint"), blockLocation(r, "slotPos1"),
							blockLocation(r, "slotPos2"), variants(r), bridge(r), maze(r), rails(r)));
				}
			}
		}
		return dungeon;
	}

	private static JsonObject toJson(BridgeSettings bridge) {
		JsonObject json = new JsonObject();
		JsonObject snowmen = new JsonObject();
		new TreeMap<>(bridge.snowmen()).forEach((number, point) -> snowmen.add(Integer.toString(number), toJson(point)));
		json.add("snowmen", snowmen);
		json.add("farPos1", toJson(bridge.farPos1()));
		json.add("farPos2", toJson(bridge.farPos2()));
		json.add("boundsPos1", toJson(bridge.boundsPos1()));
		json.add("boundsPos2", toJson(bridge.boundsPos2()));
		JsonArray jigsaws = new JsonArray();
		bridge.jigsaws().forEach(place -> jigsaws.add(toJson(place)));
		json.add("jigsaws", jigsaws);
		json.add("finalJigsaw", bridge.finalJigsaw() == null ? JsonNull.INSTANCE : toJson(bridge.finalJigsaw()));
		JsonArray presents = new JsonArray();
		bridge.presents().forEach(spot -> presents.add(toJson(spot)));
		json.add("presents", presents);
		return json;
	}

	private static BridgeSettings bridge(JsonObject room) throws DungeonException {
		if (!isSet(room, "bridge")) {
			return BridgeSettings.NONE;
		}
		JsonObject json = room.getAsJsonObject("bridge");
		List<JigsawPlace> jigsaws = new ArrayList<>();
		if (isSet(json, "jigsaws")) {
			json.getAsJsonArray("jigsaws").forEach(place -> jigsaws.add(jigsawPlace(place.getAsJsonObject())));
		}
		List<Point> presents = new ArrayList<>();
		if (isSet(json, "presents")) {
			json.getAsJsonArray("presents").forEach(spot -> presents.add(point(spot.getAsJsonObject())));
		}
		BridgeSettings bridge = new BridgeSettings(Map.of(), blockLocation(json, "farPos1"), blockLocation(json, "farPos2"),
				blockLocation(json, "boundsPos1"), blockLocation(json, "boundsPos2"),
				jigsaws, isSet(json, "finalJigsaw") ? jigsawPlace(json.getAsJsonObject("finalJigsaw")) : null,
				presents);
		if (isSet(json, "snowmen")) {
			JsonObject snowmen = json.getAsJsonObject("snowmen");
			for (String number : snowmen.keySet()) {
				bridge = bridge.withSnowman(Integer.parseInt(number), point(snowmen, number));
			}
		}
		return bridge;
	}

	private static RailsSettings rails(JsonObject room) {
		if (!isSet(room, "rails")) {
			return RailsSettings.NONE;
		}
		JsonObject json = room.getAsJsonObject("rails");
		return new RailsSettings(blockLocation(json, "areaPos1"), blockLocation(json, "areaPos2"), markers(json));
	}

	private static JsonObject toJson(MazeSettings maze) {
		JsonObject json = new JsonObject();
		json.add("corner", toJson(maze.corner()));
		json.add("starter", toJson(maze.starter()));
		json.add("exit", toJson(maze.exit()));
		JsonArray mobs = new JsonArray();
		for (MazeSettings.MobEntry mob : maze.mobs()) {
			JsonObject m = new JsonObject();
			m.addProperty("type", mob.type());
			m.addProperty("weight", mob.weight());
			mobs.add(m);
		}
		json.add("mobs", mobs);
		json.addProperty("mobCount", maze.mobCount());
		json.addProperty("arena", maze.arena());
		return json;
	}

	private static JsonElement toJson(MazeEdge edge) {
		if (edge == null) {
			return JsonNull.INSTANCE;
		}
		JsonObject json = new JsonObject();
		json.addProperty("side", edge.side().key());
		json.addProperty("index", edge.index());
		return json;
	}

	/** Mazes of the time before the user's pieces (box, starter room, palettes, trees) only keep their mobs. */
	private static MazeSettings maze(JsonObject room) {
		if (!isSet(room, "maze")) {
			return MazeSettings.NONE;
		}
		JsonObject json = room.getAsJsonObject("maze");
		List<MazeSettings.MobEntry> mobs = new ArrayList<>();
		if (isSet(json, "mobs")) {
			for (JsonElement element : json.getAsJsonArray("mobs")) {
				JsonObject m = element.getAsJsonObject();
				mobs.add(new MazeSettings.MobEntry(m.get("type").getAsString(), weight(m)));
			}
		}
		return new MazeSettings(blockLocation(json, "corner"), edge(json, "starter"), edge(json, "exit"), mobs,
				isSet(json, "mobCount") ? json.get("mobCount").getAsInt() : MazeSettings.DEFAULT_MOB_COUNT,
				isSet(json, "arena") && json.get("arena").getAsBoolean());
	}

	private static MazeEdge edge(JsonObject json, String key) {
		if (!isSet(json, key)) {
			return null;
		}
		JsonObject edge = json.getAsJsonObject(key);
		return Side.fromKey(edge.get("side").getAsString()).map(side -> new MazeEdge(side, edge.get("index").getAsInt()))
				.orElse(null);
	}

	private static int weight(JsonObject json) {
		return isSet(json, "weight") ? Math.max(1, json.get("weight").getAsInt()) : 1;
	}

	private static JsonObject toJson(JigsawPlace place) {
		JsonObject json = toJson(new BlockLocation(place.dimension(), place.x(), place.y(), place.z())).getAsJsonObject();
		json.addProperty("facing", place.facing().key());
		return json;
	}

	private static JigsawPlace jigsawPlace(JsonObject json) {
		return new JigsawPlace(dimension(json), json.get("x").getAsInt(), json.get("y").getAsInt(), json.get("z").getAsInt(),
				Side.fromKey(json.get("facing").getAsString()).orElseThrow());
	}

	private static JsonObject toJson(Variant variant) {
		JsonObject json = new JsonObject();
		json.addProperty("name", variant.name());
		json.add("pos1", toJson(variant.pos1()));
		json.add("pos2", toJson(variant.pos2()));
		json.add("markers", toJson(variant.markers()));
		Variant.Saved saved = variant.saved();
		if (saved == null) {
			json.add("saved", JsonNull.INSTANCE);
		} else {
			JsonObject s = new JsonObject();
			s.addProperty("sizeX", saved.size().x());
			s.addProperty("sizeY", saved.size().y());
			s.addProperty("sizeZ", saved.size().z());
			s.addProperty("savedAt", saved.savedAt());
			s.add("markers", toJson(saved.markers()));
			json.add("saved", s);
		}
		return json;
	}

	private static JsonArray toJson(VariantMarkers markers) {
		JsonArray json = new JsonArray();
		for (Marker marker : markers.all()) {
			JsonObject m = new JsonObject();
			m.addProperty("kind", marker.kind());
			if (marker.point() != null) {
				m.add("point", toJson(marker.point()));
			}
			if (marker.pos1() != null) {
				m.add("pos1", toJson(marker.pos1()));
			}
			if (marker.pos2() != null) {
				m.add("pos2", toJson(marker.pos2()));
			}
			if (!marker.data().isEmpty()) {
				JsonObject data = new JsonObject();
				new TreeMap<>(marker.data()).forEach(data::addProperty);
				m.add("data", data);
			}
			json.add(m);
		}
		return json;
	}

	private static List<Variant> variants(JsonObject room) {
		List<Variant> variants = new ArrayList<>();
		if (isSet(room, "variants")) {
			for (JsonElement element : room.getAsJsonArray("variants")) {
				variants.add(variant(element.getAsJsonObject()));
			}
		}
		return variants;
	}

	private static Variant variant(JsonObject json) {
		Variant.Saved saved = null;
		if (isSet(json, "saved")) {
			JsonObject s = json.getAsJsonObject("saved");
			saved = new Variant.Saved(new BoxSize(s.get("sizeX").getAsInt(), s.get("sizeY").getAsInt(),
					s.get("sizeZ").getAsInt()), markers(s), s.get("savedAt").getAsLong());
		}
		return new Variant(json.get("name").getAsString(), blockLocation(json, "pos1"), blockLocation(json, "pos2"),
				markers(json), saved);
	}

	private static VariantMarkers markers(JsonObject parent) {
		List<Marker> markers = new ArrayList<>();
		if (isSet(parent, "markers")) {
			for (JsonElement element : parent.getAsJsonArray("markers")) {
				JsonObject m = element.getAsJsonObject();
				Map<String, String> data = new TreeMap<>();
				if (isSet(m, "data")) {
					m.getAsJsonObject("data").entrySet().forEach(e -> data.put(e.getKey(), e.getValue().getAsString()));
				}
				markers.add(new Marker(m.get("kind").getAsString(), point(m, "point"), blockLocation(m, "pos1"),
						blockLocation(m, "pos2"), data));
			}
		}
		return new VariantMarkers(markers);
	}

	private static JsonElement toJson(BlockLocation block) {
		if (block == null) {
			return JsonNull.INSTANCE;
		}
		JsonObject json = new JsonObject();
		json.addProperty("dimension", block.dimension());
		json.addProperty("x", block.x());
		json.addProperty("y", block.y());
		json.addProperty("z", block.z());
		return json;
	}

	private static JsonElement toJson(Point point) {
		if (point == null) {
			return JsonNull.INSTANCE;
		}
		JsonObject json = new JsonObject();
		json.addProperty("dimension", point.dimension());
		json.addProperty("x", point.x());
		json.addProperty("y", point.y());
		json.addProperty("z", point.z());
		json.addProperty("yaw", point.yaw());
		json.addProperty("pitch", point.pitch());
		return json;
	}

	private static BlockLocation blockLocation(JsonObject parent, String key) {
		if (!isSet(parent, key)) {
			return null;
		}
		JsonObject json = parent.getAsJsonObject(key);
		return new BlockLocation(dimension(json), json.get("x").getAsInt(), json.get("y").getAsInt(),
				json.get("z").getAsInt());
	}

	private static Point point(JsonObject parent, String key) {
		return isSet(parent, key) ? point(parent.getAsJsonObject(key)) : null;
	}

	private static Point point(JsonObject json) {
		return new Point(dimension(json), json.get("x").getAsDouble(), json.get("y").getAsDouble(),
				json.get("z").getAsDouble(), json.has("yaw") ? json.get("yaw").getAsFloat() : 0f,
				json.has("pitch") ? json.get("pitch").getAsFloat() : 0f);
	}

	private static String dimension(JsonObject json) {
		return json.has("dimension") ? json.get("dimension").getAsString() : DungeonInfo.DEFAULT_DIMENSION;
	}

	private static boolean isSet(JsonObject json, String key) {
		return json.has(key) && !json.get(key).isJsonNull();
	}
}
