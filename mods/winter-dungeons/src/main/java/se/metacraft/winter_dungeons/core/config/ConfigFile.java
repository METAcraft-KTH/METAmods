package se.metacraft.winter_dungeons.core.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import se.metacraft.winter_dungeons.core.boss.BossParty;
import se.metacraft.winter_dungeons.core.boss.BossSettings;
import se.metacraft.winter_dungeons.core.bridge.BridgeConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.Dungeons;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawBoard;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawDistances;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawRun;
import se.metacraft.winter_dungeons.core.maze.MazeConfig;
import se.metacraft.winter_dungeons.core.maze.MazeDifficulty;
import se.metacraft.winter_dungeons.core.rails.RailsConfig;
import se.metacraft.winter_dungeons.core.room.RoomParty;
import se.metacraft.winter_dungeons.core.room.RoomsConfig;
import se.metacraft.winter_dungeons.core.run.SpectatorMode;
import se.metacraft.winter_dungeons.core.sound.Sound;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.core.sound.SoundSettings;
import se.metacraft.winter_dungeons.core.util.ColourScheme;
import se.metacraft.winter_dungeons.core.util.ColourSchemes;
import se.metacraft.winter_dungeons.core.util.NameGradient;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reads {@code config/dungeons.json}, writing it with the defaults first if it doesn't exist.
 * Keys missing from the file fall back to the defaults.
 */
public final class ConfigFile {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private final Path path;

	public ConfigFile(Path path) {
		this.path = path;
	}

	/** @throws DungeonException if the file exists but is invalid (the message says why) */
	public DungeonsConfig load() throws DungeonException {
		try {
			if (!Files.exists(path)) {
				Files.createDirectories(path.toAbsolutePath().getParent());
				Files.writeString(path, GSON.toJson(toJson(DungeonsConfig.defaults())), StandardCharsets.UTF_8);
			}
			return fromJson(GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), JsonObject.class));
		} catch (IOException e) {
			throw new UncheckedIOException("Could not read " + path, e);
		} catch (JsonParseException | IllegalStateException | ClassCastException | NumberFormatException e) {
			throw invalid(e.getMessage());
		}
	}

	private DungeonException invalid(String reason) {
		return new DungeonException(path.getFileName() + " is invalid: " + reason);
	}

	private static JsonObject toJson(DungeonsConfig config) {
		JsonObject json = new JsonObject();
		json.addProperty("countdownSeconds", config.countdownSeconds());
		json.addProperty("cooldownMinutes", config.cooldownMinutes());
		json.addProperty("extraPlayerBonus", config.extraPlayerBonus());
		JsonObject table = new JsonObject();
		for (Difficulty difficulty : Difficulty.values()) {
			DifficultySettings settings = config.difficulty(difficulty);
			JsonObject row = new JsonObject();
			row.addProperty("mobHealth", settings.mobHealth());
			row.addProperty("mobDamage", settings.mobDamage());
			row.addProperty("mobCount", settings.mobCount());
			row.addProperty("timeLimit", settings.timeLimit());
			table.add(difficulty.configKey(), row);
		}
		json.add("difficulties", table);
		JsonObject boss = new JsonObject();
		boss.addProperty("healthMultiplier", config.boss().healthMultiplier());
		boss.addProperty("damageMultiplier", config.boss().damageMultiplier());
		JsonArray players = new JsonArray();
		for (BossParty party : config.boss().players()) {
			JsonObject row = new JsonObject();
			row.addProperty("health", party.health());
			row.addProperty("minions", party.minions());
			row.addProperty("damage", party.damage());
			players.add(row);
		}
		boss.add("players", players);
		json.add("boss", boss);
		json.addProperty("spectatorMode", config.spectatorMode().configKey());
		JsonObject schemes = new JsonObject();
		config.schemes().all().forEach((name, scheme) -> {
			JsonObject colours = new JsonObject();
			if (scheme.gradient() != null) {
				JsonArray stops = new JsonArray();
				scheme.gradient().hexStops().forEach(stops::add);
				colours.add("name", stops);
			} else {
				colours.addProperty("name", scheme.name());
			}
			if (scheme.bold()) {
				colours.addProperty("bold", true);
			}
			colours.addProperty("label", scheme.label());
			colours.addProperty("value", scheme.value());
			schemes.add(name, colours);
		});
		json.add("schemes", schemes);
		JsonObject sounds = new JsonObject();
		for (SoundMoment moment : SoundMoment.values()) {
			SoundSettings.Entry entry = config.sounds().entry(moment);
			JsonObject row = new JsonObject();
			row.addProperty("sound", entry.sound().id());
			row.addProperty("volume", entry.sound().volume());
			row.addProperty("pitch", entry.sound().pitch());
			row.addProperty("enabled", entry.enabled());
			sounds.add(moment.configKey(), row);
		}
		json.add("sounds", sounds);
		JsonObject pack = new JsonObject();
		pack.addProperty("enabled", config.resourcePack().enabled());
		pack.addProperty("address", config.resourcePack().address());
		pack.addProperty("port", config.resourcePack().port());
		pack.addProperty("url", config.resourcePack().url());
		pack.addProperty("required", config.resourcePack().required());
		json.add("resourcePack", pack);
		JsonObject rooms = new JsonObject();
		rooms.addProperty("checkpointDamage", config.rooms().checkpointDamage());
		rooms.addProperty("presentSpacing", config.rooms().presentSpacing());
		JsonObject shuffle = new JsonObject();
		for (Difficulty difficulty : Difficulty.values()) {
			JsonObject row = new JsonObject();
			row.addProperty("4x4", config.rooms().jigsaws(difficulty).small());
			row.addProperty("5x5", config.rooms().jigsaws(difficulty).finalJigsaw());
			shuffle.add(difficulty.configKey(), row);
		}
		rooms.add("jigsawShuffle", shuffle);
		JsonObject rails = new JsonObject();
		JsonObject fuel = new JsonObject();
		for (Difficulty difficulty : Difficulty.values()) {
			fuel.addProperty(difficulty.configKey(), config.rooms().rails().fuel(difficulty));
		}
		rails.add("fuel", fuel);
		rails.addProperty("rails", config.rooms().rails().rails());
		rails.addProperty("cartSpeed", config.rooms().rails().cartSpeed());
		rails.addProperty("returnSeconds", config.rooms().rails().returnSeconds());
		rails.addProperty("chestSpacing", config.rooms().rails().chestSpacing());
		rooms.add("rails", rails);
		BridgeConfig bridgeConfig = config.rooms().bridge();
		JsonObject bridge = new JsonObject();
		bridge.addProperty("health", bridgeConfig.health());
		bridge.addProperty("damage", bridgeConfig.damage());
		bridge.addProperty("clawDamage", bridgeConfig.clawDamage());
		bridge.addProperty("clawReach", bridgeConfig.clawReach());
		bridge.addProperty("clawFrom", bridgeConfig.clawFrom());
		bridge.addProperty("knockback", bridgeConfig.knockback());
		bridge.addProperty("knockbackUp", bridgeConfig.knockbackUp());
		bridge.addProperty("hitboxScale", bridgeConfig.hitboxScale());
		bridge.addProperty("reach", bridgeConfig.reach());
		bridge.addProperty("aimHeight", bridgeConfig.aimHeight());
		bridge.addProperty("throwSpeed", bridgeConfig.throwSpeed());
		bridge.addProperty("gravity", bridgeConfig.gravity());
		bridge.addProperty("spread", bridgeConfig.spread());
		bridge.addProperty("mostSpread", bridgeConfig.mostSpread());
		bridge.addProperty("barrageTicks", bridgeConfig.barrageTicks());
		bridge.addProperty("shortestBarrageTicks", bridgeConfig.shortestBarrageTicks());
		bridge.addProperty("wakeDistance", bridgeConfig.wakeDistance());
		rooms.add("bridge", bridge);
		MazeConfig mazeConfig = config.rooms().maze();
		JsonObject maze = new JsonObject();
		JsonObject mazeDifficulties = new JsonObject();
		for (Difficulty difficulty : Difficulty.values()) {
			MazeDifficulty settings = mazeConfig.difficulty(difficulty);
			JsonObject row = new JsonObject();
			row.addProperty("loops", settings.loops());
			row.addProperty("ornamentReach", settings.ornamentReach());
			row.addProperty("extraOrnaments", settings.extraOrnaments());
			mazeDifficulties.add(difficulty.configKey(), row);
		}
		maze.add("difficulties", mazeDifficulties);
		maze.addProperty("ornamentSpacing", mazeConfig.ornamentSpacing());
		maze.addProperty("mobSpacing", mazeConfig.mobSpacing());
		maze.addProperty("mobStarterWalk", mazeConfig.mobStarterWalk());
		maze.addProperty("mobRange", mazeConfig.mobRange());
		maze.addProperty("mobHidden", mazeConfig.mobHidden());
		maze.addProperty("roomMobs", mazeConfig.roomMobs());
		rooms.add("maze", maze);
		JsonArray roomPlayers = new JsonArray();
		for (RoomParty party : config.rooms().players()) {
			JsonObject row = new JsonObject();
			row.addProperty("chests", party.chests());
			row.addProperty("snowmanHealth", party.snowmanHealth());
			row.addProperty("ornaments", party.ornaments());
			row.addProperty("farthestOrnament", party.farthestOrnament());
			row.addProperty("presents", party.presents());
			roomPlayers.add(row);
		}
		rooms.add("players", roomPlayers);
		json.add("rooms", rooms);
		return json;
	}

	/**
	 * Until 2026-12-12 the difficulties were Normal, Medium and Hard; now they are Easy, Normal and Hard. Every table
	 * that still has a {@code medium} key is read as the old names: {@code normal} becomes {@code easy} and
	 * {@code medium} becomes {@code normal}.
	 */
	static void renameOldDifficulties(JsonElement element) {
		if (element instanceof JsonArray array) {
			array.forEach(ConfigFile::renameOldDifficulties);
			return;
		}
		if (!(element instanceof JsonObject object)) {
			return;
		}
		if (object.has("medium") && !object.has("easy")) {
			JsonElement oldNormal = object.remove("normal");
			JsonElement medium = object.remove("medium");
			if (oldNormal != null) {
				object.add("easy", oldNormal);
			}
			object.add("normal", medium);
		}
		object.entrySet().forEach(entry -> renameOldDifficulties(entry.getValue()));
	}

	private DungeonsConfig fromJson(JsonObject json) throws DungeonException {
		if (json == null) {
			throw invalid("file is empty");
		}
		renameOldDifficulties(json);
		DungeonsConfig defaults = DungeonsConfig.defaults();
		int countdown = json.has("countdownSeconds") ? json.get("countdownSeconds").getAsInt() : defaults.countdownSeconds();
		if (countdown < 1) {
			throw invalid("countdownSeconds must be at least 1");
		}
		int cooldown = json.has("cooldownMinutes") ? json.get("cooldownMinutes").getAsInt() : defaults.cooldownMinutes();
		if (cooldown < 0) {
			throw invalid("cooldownMinutes can't be negative");
		}
		double bonus = number(json, "extraPlayerBonus", defaults.extraPlayerBonus());

		JsonObject table = object(json, "difficulties");
		Map<Difficulty, DifficultySettings> difficulties = new EnumMap<>(Difficulty.class);
		for (Difficulty difficulty : Difficulty.values()) {
			DifficultySettings fallback = defaults.difficulty(difficulty);
			JsonObject row = object(table, difficulty.configKey());
			difficulties.put(difficulty, new DifficultySettings(
					number(row, "mobHealth", fallback.mobHealth()),
					number(row, "mobDamage", fallback.mobDamage()),
					number(row, "mobCount", fallback.mobCount()),
					number(row, "timeLimit", fallback.timeLimit())));
		}

		JsonObject boss = object(json, "boss");
		BossSettings bossSettings = new BossSettings(
				number(boss, "healthMultiplier", defaults.boss().healthMultiplier()),
				number(boss, "damageMultiplier", defaults.boss().damageMultiplier()),
				boss.has("players") ? parties(boss.getAsJsonArray("players")) : defaults.boss().players());
		SpectatorMode spectatorMode = defaults.spectatorMode();
		if (json.has("spectatorMode")) {
			spectatorMode = SpectatorMode.fromConfigKey(json.get("spectatorMode").getAsString())
					.orElseThrow(() -> invalid("spectatorMode must be \"lock\" or \"fallback\""));
		}
		ColourSchemes schemes = json.has("schemes") ? schemes(json.getAsJsonObject("schemes")) : defaults.schemes();
		SoundSettings sounds = json.has("sounds") ? sounds(json.getAsJsonObject("sounds")) : defaults.sounds();
		return new DungeonsConfig(countdown, bonus, difficulties, bossSettings, spectatorMode, schemes, sounds,
				resourcePack(object(json, "resourcePack")), rooms(object(json, "rooms")), cooldown);
	}

	/** {@code rooms}; its {@code players}: one row for 1 player, one for 2, ... */
	private RoomsConfig rooms(JsonObject json) throws DungeonException {
		RoomsConfig defaults = RoomsConfig.defaults();
		double checkpointDamage = number(json, "checkpointDamage", defaults.checkpointDamage());
		if (!(checkpointDamage >= 0)) {
			throw invalid("rooms.checkpointDamage can't be negative");
		}
		double presentSpacing = number(json, "presentSpacing", defaults.presentSpacing());
		if (!(presentSpacing >= 0)) {
			throw invalid("rooms.presentSpacing can't be negative");
		}
		Map<Difficulty, JigsawDistances> jigsaws = new EnumMap<>(Difficulty.class);
		for (Difficulty difficulty : Difficulty.values()) {
			JsonObject row = object(object(json, "jigsawShuffle"), difficulty.configKey());
			jigsaws.put(difficulty, new JigsawDistances(
					distance(row, difficulty, "4x4", JigsawRun.SMALL_SIZE, defaults.jigsaws(difficulty).small()),
					distance(row, difficulty, "5x5", JigsawRun.FINAL_SIZE, defaults.jigsaws(difficulty).finalJigsaw())));
		}
		RailsConfig rails = rails(object(json, "rails"));
		BridgeConfig bridge = bridge(object(json, "bridge"));
		MazeConfig maze = maze(object(json, "maze"));
		if (!json.has("players")) {
			return new RoomsConfig(defaults.players(), checkpointDamage, jigsaws, rails, bridge, maze,
					presentSpacing);
		}
		List<RoomParty> parties = new ArrayList<>();
		for (JsonElement element : json.getAsJsonArray("players")) {
			JsonObject row = element.getAsJsonObject();
			String where = "rooms.players row " + (parties.size() + 1);
			for (String key : List.of("chests", "snowmanHealth", "ornaments", "farthestOrnament", "presents")) {
				if (!row.has(key)) {
					throw invalid(where + ": " + key + " is missing");
				}
			}
			RoomParty party = new RoomParty(row.get("chests").getAsInt(), row.get("snowmanHealth").getAsDouble(),
					row.get("ornaments").getAsInt(), row.get("farthestOrnament").getAsDouble(),
					row.get("presents").getAsInt());
			if (party.chests() < 1 || party.ornaments() < 1 || party.presents() < 0 || !(party.snowmanHealth() > 0)
					|| !(party.farthestOrnament() > 0 && party.farthestOrnament() <= 1)) {
				throw invalid(where + ": chests and ornaments must be at least 1, snowmanHealth above 0,"
						+ " farthestOrnament above 0 and at most 1, and presents not negative");
			}
			parties.add(party);
		}
		if (parties.isEmpty()) {
			throw invalid("rooms.players needs at least one row");
		}
		return new RoomsConfig(parties, checkpointDamage, jigsaws, rails, bridge, maze, presentSpacing);
	}

	/** {@code rooms.bridge}. */
	private BridgeConfig bridge(JsonObject json) throws DungeonException {
		BridgeConfig defaults = BridgeConfig.defaults();
		BridgeConfig bridge = new BridgeConfig(number(json, "health", defaults.health()),
				number(json, "damage", defaults.damage()), number(json, "clawDamage", defaults.clawDamage()),
				number(json, "clawReach", defaults.clawReach()), number(json, "clawFrom", defaults.clawFrom()),
				number(json, "knockback", defaults.knockback()), number(json, "knockbackUp", defaults.knockbackUp()),
				number(json, "hitboxScale", defaults.hitboxScale()), number(json, "reach", defaults.reach()),
				number(json, "aimHeight", defaults.aimHeight()), number(json, "throwSpeed", defaults.throwSpeed()),
				number(json, "gravity", defaults.gravity()), number(json, "spread", defaults.spread()),
				number(json, "mostSpread", defaults.mostSpread()),
				(int) number(json, "barrageTicks", defaults.barrageTicks()),
				(int) number(json, "shortestBarrageTicks", defaults.shortestBarrageTicks()),
				number(json, "wakeDistance", defaults.wakeDistance()));
		if (!(bridge.health() > 0 && bridge.hitboxScale() > 0 && bridge.hitboxScale() <= 16)) {
			throw invalid("rooms.bridge: health and hitboxScale must be above 0, hitboxScale at most 16");
		}
		if (!(bridge.damage() >= 0 && bridge.clawDamage() >= 0 && bridge.clawReach() >= 0 && bridge.clawFrom() >= 0
				&& bridge.knockback() >= 0 && bridge.knockbackUp() >= 0 && bridge.aimHeight() >= 0 && bridge.gravity() >= 0
				&& bridge.spread() >= 0 && bridge.mostSpread() >= 0)) {
			throw invalid("rooms.bridge: nothing can be negative");
		}
		if (!(bridge.reach() > 0 && bridge.reach() <= 128 && bridge.throwSpeed() >= 0.5 && bridge.throwSpeed() <= 10)) {
			throw invalid("rooms.bridge: reach must be above 0 and at most 128, throwSpeed 0.5 to 10");
		}
		if (bridge.barrageTicks() < 1 || bridge.shortestBarrageTicks() < 1) {
			throw invalid("rooms.bridge: barrageTicks and shortestBarrageTicks must be at least 1");
		}
		if (!(bridge.wakeDistance() > 0 && bridge.wakeDistance() <= 1000)) {
			throw invalid("rooms.bridge.wakeDistance must be above 0 and at most 1000");
		}
		return bridge;
	}

	/** {@code rooms.maze}. */
	private MazeConfig maze(JsonObject json) throws DungeonException {
		MazeConfig defaults = MazeConfig.defaults();
		// The old "loops" for every Difficulty is ignored: each has its own now.
		Map<Difficulty, MazeDifficulty> difficulties = new EnumMap<>(Difficulty.class);
		for (Difficulty difficulty : Difficulty.values()) {
			MazeDifficulty fallback = defaults.difficulty(difficulty);
			JsonObject row = object(object(json, "difficulties"), difficulty.configKey());
			MazeDifficulty settings = new MazeDifficulty(number(row, "loops", fallback.loops()),
					number(row, "ornamentReach", fallback.ornamentReach()),
					(int) number(row, "extraOrnaments", fallback.extraOrnaments()));
			String problem = settings.problem();
			if (!problem.isEmpty()) {
				throw invalid("rooms.maze.difficulties." + difficulty.configKey() + ": " + problem);
			}
			difficulties.put(difficulty, settings);
		}
		MazeConfig maze = new MazeConfig(difficulties,
				number(json, "ornamentSpacing", defaults.ornamentSpacing()), number(json, "mobSpacing", defaults.mobSpacing()),
				number(json, "mobStarterWalk", defaults.mobStarterWalk()), number(json, "mobRange", defaults.mobRange()),
				number(json, "mobHidden", defaults.mobHidden()), (int) number(json, "roomMobs", defaults.roomMobs()));
		if (maze.roomMobs() < 0 || maze.roomMobs() > MazeConfig.MOST_ROOM_MOBS) {
			throw invalid("rooms.maze.roomMobs must be 0 to " + MazeConfig.MOST_ROOM_MOBS);
		}
		if (!(maze.ornamentSpacing() >= 0 && maze.mobSpacing() >= 0 && maze.mobStarterWalk() >= 0 && maze.mobHidden() >= 0)) {
			throw invalid("rooms.maze: distances can't be negative");
		}
		if (!(maze.mobRange() > maze.mobHidden() && maze.mobRange() <= 128)) {
			throw invalid("rooms.maze.mobRange must be more than mobHidden and at most 128");
		}
		return maze;
	}

	/** {@code rooms.rails}; nothing with which a Run couldn't be finished. */
	private RailsConfig rails(JsonObject json) throws DungeonException {
		RailsConfig defaults = RailsConfig.defaults();
		Map<Difficulty, Double> fuel = new EnumMap<>(Difficulty.class);
		for (Difficulty difficulty : Difficulty.values()) {
			double factor = number(object(json, "fuel"), difficulty.configKey(), defaults.fuel(difficulty));
			if (!(factor >= 1 && factor <= 1000)) {
				throw invalid("rooms.rails.fuel." + difficulty.configKey() + " must be 1 to 1000");
			}
			fuel.put(difficulty, factor);
		}
		RailsConfig rails = new RailsConfig(fuel, number(json, "rails", defaults.rails()),
				number(json, "cartSpeed", defaults.cartSpeed()),
				json.has("returnSeconds") ? json.get("returnSeconds").getAsInt() : defaults.returnSeconds(),
				number(json, "chestSpacing", defaults.chestSpacing()));
		if (!(rails.rails() >= 1 && rails.rails() <= 10)) {
			throw invalid("rooms.rails.rails must be 1 to 10");
		}
		if (!(rails.cartSpeed() > 0 && rails.cartSpeed() <= 20)) {
			throw invalid("rooms.rails.cartSpeed must be above 0 and at most 20");
		}
		if (rails.returnSeconds() < 0) {
			throw invalid("rooms.rails.returnSeconds can't be negative");
		}
		if (!(rails.chestSpacing() >= 2)) {
			throw invalid("rooms.rails.chestSpacing must be at least 2");
		}
		return rails;
	}

	private int distance(JsonObject row, Difficulty difficulty, String key, int size, int fallback) throws DungeonException {
		int distance = row.has(key) ? row.get(key).getAsInt() : fallback;
		if (distance < 1 || distance > JigsawBoard.mostDistance(size)) {
			throw invalid("rooms.jigsawShuffle." + difficulty.configKey() + "." + key + " must be 1 to "
					+ JigsawBoard.mostDistance(size));
		}
		return distance;
	}

	/** {@code boss.players}: one row for 1 player, one for 2, ... */
	private List<BossParty> parties(JsonArray rows) throws DungeonException {
		List<BossParty> parties = new ArrayList<>();
		for (JsonElement element : rows) {
			JsonObject row = element.getAsJsonObject();
			String where = "boss.players row " + (parties.size() + 1);
			for (String key : List.of("health", "minions", "damage")) {
				if (!row.has(key)) {
					throw invalid(where + ": " + key + " is missing");
				}
			}
			BossParty party = new BossParty(row.get("health").getAsDouble(), row.get("minions").getAsInt(),
					row.get("damage").getAsDouble());
			if (!(party.health() > 0) || party.minions() < 1 || !(party.damage() >= 0)) {
				throw invalid(where + ": health must be above 0, minions at least 1 and damage not negative");
			}
			parties.add(party);
		}
		if (parties.isEmpty()) {
			throw invalid("boss.players needs at least one row");
		}
		return parties;
	}

	private ResourcePackSettings resourcePack(JsonObject json) throws DungeonException {
		ResourcePackSettings fallback = ResourcePackSettings.DEFAULT;
		int port = json.has("port") ? json.get("port").getAsInt() : fallback.port();
		if (port < 1 || port > 65535) {
			throw invalid("resourcePack.port must be 1 to 65535");
		}
		String address = json.has("address") ? json.get("address").getAsString().strip() : fallback.address();
		if (address.isEmpty()) {
			throw invalid("resourcePack.address is empty");
		}
		return new ResourcePackSettings(
				json.has("enabled") ? json.get("enabled").getAsBoolean() : fallback.enabled(), address, port,
				json.has("url") ? json.get("url").getAsString().strip() : fallback.url(),
				json.has("required") ? json.get("required").getAsBoolean() : fallback.required());
	}

	/** Each entry may leave out any key (the moment's default is used); unknown ids are checked later, in game. */
	private SoundSettings sounds(JsonObject json) throws DungeonException {
		Map<SoundMoment, SoundSettings.Entry> entries = new EnumMap<>(SoundMoment.class);
		for (String key : json.keySet()) {
			SoundMoment moment = SoundMoment.fromConfigKey(key)
					.orElseThrow(() -> invalid("sounds." + key + " is not a sound moment"));
			JsonObject row = json.getAsJsonObject(key);
			Sound fallback = moment.defaultSound();
			String id = fallback.id();
			if (row.has("sound")) {
				String text = row.get("sound").getAsString();
				id = Sound.normalisedId(text)
						.orElseThrow(() -> invalid("sounds." + key + ": \"" + text + "\" is not a sound id"));
			}
			double volume = number(row, "volume", fallback.volume());
			double pitch = number(row, "pitch", fallback.pitch());
			if (volume < 0) {
				throw invalid("sounds." + key + ": volume can't be negative");
			}
			if (pitch <= 0) {
				throw invalid("sounds." + key + ": pitch must be above 0");
			}
			boolean enabled = !row.has("enabled") || row.get("enabled").getAsBoolean();
			entries.put(moment, new SoundSettings.Entry(new Sound(id, volume, pitch), enabled));
		}
		return new SoundSettings(entries);
	}

	private ColourSchemes schemes(JsonObject json) throws DungeonException {
		Map<String, ColourScheme> schemes = new LinkedHashMap<>();
		for (String name : json.keySet()) {
			if (!Dungeons.VALID_NAME.matcher(name).matches()) {
				throw invalid("scheme name \"" + name + "\" may only use letters, digits, _ and -");
			}
			JsonObject colours = json.getAsJsonObject(name);
			boolean bold = colours.has("bold") && colours.get("bold").getAsBoolean();
			if (colours.has("name") && colours.get("name").isJsonArray()) {
				schemes.put(name, ColourScheme.gradient(gradient(colours.getAsJsonArray("name"), name), bold,
						colour(colours, name, "label"), colour(colours, name, "value")));
			} else {
				schemes.put(name, new ColourScheme(colour(colours, name, "name"), colour(colours, name, "label"),
						colour(colours, name, "value"), null, bold));
			}
		}
		return new ColourSchemes(schemes);
	}

	/** A {@code "name": ["#RRGGBB", ...]} gradient: 2+ hex colours. */
	private NameGradient gradient(JsonArray stops, String schemeName) throws DungeonException {
		List<String> hex = new ArrayList<>();
		for (JsonElement stop : stops) {
			hex.add(stop.isJsonPrimitive() ? stop.getAsString() : stop.toString());
		}
		try {
			return NameGradient.of(hex);
		} catch (IllegalArgumentException e) {
			throw invalid("scheme " + schemeName + ": " + e.getMessage());
		}
	}

	private String colour(JsonObject scheme, String schemeName, String key) throws DungeonException {
		if (!scheme.has(key) || scheme.get(key).isJsonNull()) {
			throw invalid("scheme " + schemeName + ": " + key + " colour is missing");
		}
		String colour = scheme.get(key).getAsString();
		if (!ColourScheme.isColour(colour)) {
			throw invalid("scheme " + schemeName + ": " + key + " colour \"" + colour
					+ "\" is not a Minecraft colour name or #RRGGBB");
		}
		return colour;
	}

	private static JsonObject object(JsonObject parent, String key) {
		return parent.has(key) ? parent.getAsJsonObject(key) : new JsonObject();
	}

	private static double number(JsonObject parent, String key, double fallback) {
		return parent.has(key) ? parent.get(key).getAsDouble() : fallback;
	}
}
