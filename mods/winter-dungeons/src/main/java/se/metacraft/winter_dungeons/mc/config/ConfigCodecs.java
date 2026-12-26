package se.metacraft.winter_dungeons.mc.config;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import se.metacraft.winter_dungeons.core.boss.BossParty;
import se.metacraft.winter_dungeons.core.boss.BossSettings;
import se.metacraft.winter_dungeons.core.bridge.BridgeConfig;
import se.metacraft.winter_dungeons.core.config.DifficultySettings;
import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.config.ResourcePackSettings;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.Dungeons;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawDistances;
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

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

import static se.metacraft.winter_dungeons.mc.util.Codecs.withDefault;

/**
 * {@code config/dungeons.json}. Every key may be left out, for its default. All checks are part of the codecs
 * ({@link ConfigChecks}), so that the config screen can't save what the next start would refuse.
 */
final class ConfigCodecs {
	private static final DungeonsConfig DEFAULTS = DungeonsConfig.defaults();

	/** No infinity ({@code 1e999}) or NaN: what is calculated from them fails much later, in the middle of a tick. */
	private static final Codec<Double> NUMBER = Codec.DOUBLE.validate(number -> Double.isFinite(number)
			? DataResult.success(number) : ConfigChecks.refuse("Not a usable number: " + number));

	private static final Codec<BossParty> BOSS_PARTY = RecordCodecBuilder.create(i -> i.group(
			required(NUMBER, "health", "boss.players").forGetter(BossParty::health),
			required(Codec.INT, "minions", "boss.players").forGetter(BossParty::minions),
			required(NUMBER, "damage", "boss.players").forGetter(BossParty::damage)
	).apply(i, BossParty::new));

	private static final Codec<BossSettings> BOSS = RecordCodecBuilder.<BossSettings>create(i -> i.group(
			withDefault(NUMBER, "healthMultiplier", DEFAULTS.boss().healthMultiplier())
					.forGetter(BossSettings::healthMultiplier),
			withDefault(NUMBER, "damageMultiplier", DEFAULTS.boss().damageMultiplier())
					.forGetter(BossSettings::damageMultiplier),
			withDefault(BOSS_PARTY.listOf(), "players", DEFAULTS.boss().players()).forGetter(BossSettings::players)
	).apply(i, BossSettings::new)).validate(ConfigChecks::boss);

	private static final Codec<SpectatorMode> SPECTATOR_MODE = Codec.STRING.comapFlatMap(
			key -> SpectatorMode.fromConfigKey(key).map(DataResult::success)
					.orElseGet(() -> ConfigChecks.refuse("spectatorMode must be \"lock\" or \"fallback\"")),
			SpectatorMode::configKey);

	/** As written: the name is one colour or the stops of a gradient. */
	private record SchemeEntry(Optional<Either<String, List<String>>> name, boolean bold, Optional<String> label,
			Optional<String> value) {
		private static final Codec<SchemeEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.either(Codec.STRING, Codec.STRING.listOf()).optionalFieldOf("name").forGetter(SchemeEntry::name),
				Codec.BOOL.optionalFieldOf("bold", false).forGetter(SchemeEntry::bold),
				Codec.STRING.optionalFieldOf("label").forGetter(SchemeEntry::label),
				Codec.STRING.optionalFieldOf("value").forGetter(SchemeEntry::value)
		).apply(i, SchemeEntry::new));

		private static SchemeEntry of(ColourScheme scheme) {
			Either<String, List<String>> name = scheme.gradient() == null ? Either.left(scheme.name())
					: Either.right(scheme.gradient().hexStops());
			return new SchemeEntry(Optional.of(name), scheme.bold(), Optional.of(scheme.label()), Optional.of(scheme.value()));
		}

		private ColourScheme scheme(String scheme) throws DungeonException {
			Optional<List<String>> stops = name.flatMap(either -> either.right());
			if (stops.isEmpty()) {
				return new ColourScheme(colour(scheme, "name", name.flatMap(either -> either.left())), colour(scheme, "label", label),
						colour(scheme, "value", value), null, bold);
			}
			try {
				return ColourScheme.gradient(NameGradient.of(stops.get()), bold, colour(scheme, "label", label),
						colour(scheme, "value", value));
			} catch (IllegalArgumentException e) {
				throw new DungeonException("scheme " + scheme + ": " + e.getMessage());
			}
		}

		private static String colour(String scheme, String key, Optional<String> colour) throws DungeonException {
			if (colour.isEmpty()) {
				throw new DungeonException("scheme " + scheme + ": " + key + " colour is missing");
			}
			if (!ColourScheme.isColour(colour.get())) {
				throw new DungeonException("scheme " + scheme + ": " + key + " colour \"" + colour.get()
						+ "\" is not a Minecraft colour name or #RRGGBB");
			}
			return colour.get();
		}
	}

	private static final Codec<ColourSchemes> SCHEMES = Codec.unboundedMap(Codec.STRING, SchemeEntry.CODEC)
			.comapFlatMap(entries -> attempt(() -> schemes(entries)), schemes -> {
				Map<String, SchemeEntry> entries = new LinkedHashMap<>();
				schemes.all().forEach((name, scheme) -> entries.put(name, SchemeEntry.of(scheme)));
				return entries;
			});

	/** As written: what is left out is the moment's default. */
	private record SoundEntry(Optional<String> sound, Optional<Double> volume, Optional<Double> pitch, boolean enabled) {
		private static final Codec<SoundEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.optionalFieldOf("sound").forGetter(SoundEntry::sound),
				NUMBER.optionalFieldOf("volume").forGetter(SoundEntry::volume),
				NUMBER.optionalFieldOf("pitch").forGetter(SoundEntry::pitch),
				withDefault(Codec.BOOL, "enabled", true).forGetter(SoundEntry::enabled)
		).apply(i, SoundEntry::new));

		private static SoundEntry of(SoundSettings.Entry entry) {
			return new SoundEntry(Optional.of(entry.sound().id()), Optional.of(entry.sound().volume()),
					Optional.of(entry.sound().pitch()), entry.enabled());
		}

		private SoundSettings.Entry entry(SoundMoment moment) throws DungeonException {
			String where = "sounds." + moment.configKey() + ": ";
			Sound fallback = moment.defaultSound();
			String text = sound.orElse(fallback.id());
			String id = Sound.normalisedId(text)
					.orElseThrow(() -> new DungeonException(where + "\"" + text + "\" is not a sound id"));
			Sound played = new Sound(id, volume.orElse(fallback.volume()), pitch.orElse(fallback.pitch()));
			if (played.volume() < 0) {
				throw new DungeonException(where + "volume can't be negative");
			}
			if (played.pitch() <= 0) {
				throw new DungeonException(where + "pitch must be above 0");
			}
			return new SoundSettings.Entry(played, enabled);
		}
	}

	private static final Codec<ResourcePackSettings> RESOURCE_PACK = resourcePack(ResourcePackSettings.DEFAULT);
	private static final Codec<RailsConfig> RAILS = rails(RailsConfig.defaults());
	private static final Codec<BridgeConfig> BRIDGE = bridge(BridgeConfig.defaults());
	private static final Codec<MazeConfig> MAZE = maze(MazeConfig.defaults());
	private static final Codec<RoomsConfig> ROOMS = rooms(RoomsConfig.defaults());

	private final MapCodec<DungeonsConfig> config;
	private final Codec<DungeonsConfig> file;

	/** @param knownSound whether a sound id exists (the game's sound registry) */
	ConfigCodecs(Predicate<String> knownSound) {
		Codec<SoundSettings> sounds = Codec.unboundedMap(Codec.STRING, SoundEntry.CODEC)
				.comapFlatMap(entries -> attempt(() -> sounds(entries, knownSound)), ConfigCodecs::entries);
		config = RecordCodecBuilder.<DungeonsConfig>mapCodec(i -> i.group(
				withDefault(Codec.INT, "countdownSeconds", DEFAULTS.countdownSeconds())
						.forGetter(DungeonsConfig::countdownSeconds),
				withDefault(Codec.INT, "cooldownMinutes", DEFAULTS.cooldownMinutes())
						.forGetter(DungeonsConfig::cooldownMinutes),
				withDefault(NUMBER, "extraPlayerBonus", DEFAULTS.extraPlayerBonus())
						.forGetter(DungeonsConfig::extraPlayerBonus),
				byDifficulty("difficulties", DEFAULTS.difficulties(), ConfigCodecs::difficulty)
						.forGetter(DungeonsConfig::difficulties),
				withDefault(BOSS, "boss", DEFAULTS.boss()).forGetter(DungeonsConfig::boss),
				withDefault(SPECTATOR_MODE, "spectatorMode", DEFAULTS.spectatorMode()).forGetter(DungeonsConfig::spectatorMode),
				withDefault(SCHEMES, "schemes", DEFAULTS.schemes()).forGetter(DungeonsConfig::schemes),
				withDefault(sounds, "sounds", DEFAULTS.sounds()).forGetter(DungeonsConfig::sounds),
				withDefault(RESOURCE_PACK, "resourcePack", DEFAULTS.resourcePack()).forGetter(DungeonsConfig::resourcePack),
				withDefault(ROOMS, "rooms", DEFAULTS.rooms()).forGetter(DungeonsConfig::rooms)
		).apply(i, (countdown, cooldown, bonus, difficulties, boss, spectatorMode, schemes, played, pack, rooms) ->
				new DungeonsConfig(countdown, bonus, difficulties, boss, spectatorMode, schemes, played, pack, rooms,
						cooldown))).validate(ConfigChecks::config);
		Codec<DungeonsConfig> current = config.codec();
		file = Codec.of(current, new Decoder<>() {
			@Override
			public <T> DataResult<Pair<DungeonsConfig, T>> decode(DynamicOps<T> ops, T input) {
				return current.decode(renameOldDifficulties(new Dynamic<>(ops, input)));
			}
		});
	}

	MapCodec<DungeonsConfig> config() {
		return config;
	}

	/** Reads files with the old Difficulties too. Apart from {@link #config}, which the config screen has to understand. */
	Codec<DungeonsConfig> file() {
		return file;
	}

	// ---- old files ----

	/**
	 * Until 2026-12-12 the difficulties were Normal, Medium and Hard; now they are Easy, Normal and Hard. Every table
	 * that still has a {@code medium} key is read as the old names: {@code normal} becomes {@code easy} and
	 * {@code medium} becomes {@code normal}.
	 */
	private static <T> Dynamic<T> renameOldDifficulties(Dynamic<T> config) {
		return config.update("difficulties", ConfigCodecs::renameInTable).update("rooms", rooms -> rooms
				.update("jigsawShuffle", ConfigCodecs::renameInTable)
				.update("rails", rails -> rails.update("fuel", ConfigCodecs::renameInTable))
				.update("maze", maze -> maze.update("difficulties", ConfigCodecs::renameInTable)));
	}

	private static Dynamic<?> renameInTable(Dynamic<?> table) {
		Optional<? extends Dynamic<?>> medium = table.get("medium").result();
		if (medium.isEmpty() || table.get("easy").result().isPresent()) {
			return table;
		}
		Optional<? extends Dynamic<?>> oldNormal = table.get("normal").result();
		Dynamic<?> renamed = table.remove("medium").remove("normal").set("normal", medium.get());
		return oldNormal.isPresent() ? renamed.set("easy", oldNormal.get()) : renamed;
	}

	// ---- sections ----

	private static Codec<DifficultySettings> difficulty(DifficultySettings defaults) {
		return RecordCodecBuilder.create(i -> i.group(
				withDefault(NUMBER, "mobHealth", defaults.mobHealth()).forGetter(DifficultySettings::mobHealth),
				withDefault(NUMBER, "mobDamage", defaults.mobDamage()).forGetter(DifficultySettings::mobDamage),
				withDefault(NUMBER, "mobCount", defaults.mobCount()).forGetter(DifficultySettings::mobCount),
				withDefault(NUMBER, "timeLimit", defaults.timeLimit()).forGetter(DifficultySettings::timeLimit)
		).apply(i, DifficultySettings::new));
	}

	private static Codec<ResourcePackSettings> resourcePack(ResourcePackSettings defaults) {
		return RecordCodecBuilder.<ResourcePackSettings>create(i -> i.group(
				withDefault(Codec.BOOL, "enabled", defaults.enabled()).forGetter(ResourcePackSettings::enabled),
				withDefault(Codec.STRING, "address", defaults.address()).xmap(String::strip, address -> address)
						.forGetter(ResourcePackSettings::address),
				withDefault(Codec.INT, "port", defaults.port()).forGetter(ResourcePackSettings::port),
				withDefault(Codec.STRING, "url", defaults.url()).xmap(String::strip, url -> url)
						.forGetter(ResourcePackSettings::url),
				withDefault(Codec.BOOL, "required", defaults.required()).forGetter(ResourcePackSettings::required)
		).apply(i, ResourcePackSettings::new)).validate(ConfigChecks::resourcePack);
	}

	private static Codec<JigsawDistances> jigsaws(JigsawDistances defaults) {
		return RecordCodecBuilder.create(i -> i.group(
				withDefault(Codec.INT, "4x4", defaults.small()).forGetter(JigsawDistances::small),
				withDefault(Codec.INT, "5x5", defaults.finalJigsaw()).forGetter(JigsawDistances::finalJigsaw)
		).apply(i, JigsawDistances::new));
	}

	private static Codec<RailsConfig> rails(RailsConfig defaults) {
		return RecordCodecBuilder.<RailsConfig>create(i -> i.group(
				byDifficulty("fuel", defaults.fuel(), fuel -> NUMBER).forGetter(RailsConfig::fuel),
				withDefault(NUMBER, "rails", defaults.rails()).forGetter(RailsConfig::rails),
				withDefault(NUMBER, "cartSpeed", defaults.cartSpeed()).forGetter(RailsConfig::cartSpeed),
				withDefault(Codec.INT, "returnSeconds", defaults.returnSeconds()).forGetter(RailsConfig::returnSeconds),
				withDefault(NUMBER, "chestSpacing", defaults.chestSpacing()).forGetter(RailsConfig::chestSpacing)
		).apply(i, RailsConfig::new)).validate(ConfigChecks::rails);
	}

	/** Two of the bridge's keys: a codec takes at most 16, and it has 17. */
	private record Barrage(int ticks, int shortestTicks) {
	}

	private static Codec<BridgeConfig> bridge(BridgeConfig defaults) {
		MapCodec<Barrage> barrage = RecordCodecBuilder.mapCodec(i -> i.group(
				withDefault(Codec.INT, "barrageTicks", defaults.barrageTicks()).forGetter(Barrage::ticks),
				withDefault(Codec.INT, "shortestBarrageTicks", defaults.shortestBarrageTicks()).forGetter(Barrage::shortestTicks)
		).apply(i, Barrage::new));
		return RecordCodecBuilder.<BridgeConfig>create(i -> i.group(
				withDefault(NUMBER, "health", defaults.health()).forGetter(BridgeConfig::health),
				withDefault(NUMBER, "damage", defaults.damage()).forGetter(BridgeConfig::damage),
				withDefault(NUMBER, "clawDamage", defaults.clawDamage()).forGetter(BridgeConfig::clawDamage),
				withDefault(NUMBER, "clawReach", defaults.clawReach()).forGetter(BridgeConfig::clawReach),
				withDefault(NUMBER, "clawFrom", defaults.clawFrom()).forGetter(BridgeConfig::clawFrom),
				withDefault(NUMBER, "knockback", defaults.knockback()).forGetter(BridgeConfig::knockback),
				withDefault(NUMBER, "knockbackUp", defaults.knockbackUp()).forGetter(BridgeConfig::knockbackUp),
				withDefault(NUMBER, "hitboxScale", defaults.hitboxScale()).forGetter(BridgeConfig::hitboxScale),
				withDefault(NUMBER, "reach", defaults.reach()).forGetter(BridgeConfig::reach),
				withDefault(NUMBER, "aimHeight", defaults.aimHeight()).forGetter(BridgeConfig::aimHeight),
				withDefault(NUMBER, "throwSpeed", defaults.throwSpeed()).forGetter(BridgeConfig::throwSpeed),
				withDefault(NUMBER, "gravity", defaults.gravity()).forGetter(BridgeConfig::gravity),
				withDefault(NUMBER, "spread", defaults.spread()).forGetter(BridgeConfig::spread),
				withDefault(NUMBER, "mostSpread", defaults.mostSpread()).forGetter(BridgeConfig::mostSpread),
				barrage.forGetter(bridge -> new Barrage(bridge.barrageTicks(), bridge.shortestBarrageTicks())),
				withDefault(NUMBER, "wakeDistance", defaults.wakeDistance()).forGetter(BridgeConfig::wakeDistance)
		).apply(i, (health, damage, clawDamage, clawReach, clawFrom, knockback, knockbackUp, hitboxScale, reach, aimHeight,
				throwSpeed, gravity, spread, mostSpread, ticks, wakeDistance) -> new BridgeConfig(health, damage, clawDamage,
				clawReach, clawFrom, knockback, knockbackUp, hitboxScale, reach, aimHeight, throwSpeed, gravity, spread,
				mostSpread, ticks.ticks(), ticks.shortestTicks(), wakeDistance))).validate(ConfigChecks::bridge);
	}

	private static Codec<MazeDifficulty> mazeDifficulty(MazeDifficulty defaults) {
		return RecordCodecBuilder.create(i -> i.group(
				withDefault(NUMBER, "loops", defaults.loops()).forGetter(MazeDifficulty::loops),
				withDefault(NUMBER, "ornamentReach", defaults.ornamentReach()).forGetter(MazeDifficulty::ornamentReach),
				withDefault(Codec.INT, "extraOrnaments", defaults.extraOrnaments()).forGetter(MazeDifficulty::extraOrnaments)
		).apply(i, MazeDifficulty::new));
	}

	/** The old "loops" for every Difficulty is ignored: each has its own now. */
	private static Codec<MazeConfig> maze(MazeConfig defaults) {
		return RecordCodecBuilder.<MazeConfig>create(i -> i.group(
				byDifficulty("difficulties", defaults.difficulties(), ConfigCodecs::mazeDifficulty)
						.forGetter(MazeConfig::difficulties),
				withDefault(NUMBER, "ornamentSpacing", defaults.ornamentSpacing()).forGetter(MazeConfig::ornamentSpacing),
				withDefault(NUMBER, "mobSpacing", defaults.mobSpacing()).forGetter(MazeConfig::mobSpacing),
				withDefault(NUMBER, "mobStarterWalk", defaults.mobStarterWalk()).forGetter(MazeConfig::mobStarterWalk),
				withDefault(NUMBER, "mobRange", defaults.mobRange()).forGetter(MazeConfig::mobRange),
				withDefault(NUMBER, "mobHidden", defaults.mobHidden()).forGetter(MazeConfig::mobHidden),
				withDefault(Codec.INT, "roomMobs", defaults.roomMobs()).forGetter(MazeConfig::roomMobs)
		).apply(i, MazeConfig::new)).validate(ConfigChecks::maze);
	}

	private static Codec<RoomsConfig> rooms(RoomsConfig defaults) {
		Codec<RoomParty> party = RecordCodecBuilder.create(i -> i.group(
				required(Codec.INT, "chests", "rooms.players").forGetter(RoomParty::chests),
				required(NUMBER, "snowmanHealth", "rooms.players").forGetter(RoomParty::snowmanHealth),
				required(Codec.INT, "ornaments", "rooms.players").forGetter(RoomParty::ornaments),
				required(NUMBER, "farthestOrnament", "rooms.players").forGetter(RoomParty::farthestOrnament),
				required(Codec.INT, "presents", "rooms.players").forGetter(RoomParty::presents)
		).apply(i, RoomParty::new));
		return RecordCodecBuilder.<RoomsConfig>create(i -> i.group(
				withDefault(NUMBER, "checkpointDamage", defaults.checkpointDamage())
						.forGetter(RoomsConfig::checkpointDamage),
				withDefault(NUMBER, "presentSpacing", defaults.presentSpacing()).forGetter(RoomsConfig::presentSpacing),
				byDifficulty("jigsawShuffle", defaults.jigsaws(), ConfigCodecs::jigsaws).forGetter(RoomsConfig::jigsaws),
				withDefault(RAILS, "rails", defaults.rails()).forGetter(RoomsConfig::rails),
				withDefault(BRIDGE, "bridge", defaults.bridge()).forGetter(RoomsConfig::bridge),
				withDefault(MAZE, "maze", defaults.maze()).forGetter(RoomsConfig::maze),
				withDefault(party.listOf(), "players", defaults.players()).forGetter(RoomsConfig::players)
		).apply(i, (checkpointDamage, presentSpacing, jigsaws, rails, bridge, maze, players) -> new RoomsConfig(players,
				checkpointDamage, jigsaws, rails, bridge, maze, presentSpacing))).validate(ConfigChecks::rooms);
	}

	private static ColourSchemes schemes(Map<String, SchemeEntry> entries) throws DungeonException {
		Map<String, ColourScheme> schemes = new LinkedHashMap<>();
		for (Map.Entry<String, SchemeEntry> entry : entries.entrySet()) {
			if (!Dungeons.VALID_NAME.matcher(entry.getKey()).matches()) {
				throw new DungeonException("scheme name \"" + entry.getKey() + "\" may only use letters, digits, _ and -");
			}
			schemes.put(entry.getKey(), entry.getValue().scheme(entry.getKey()));
		}
		return new ColourSchemes(schemes);
	}

	private static SoundSettings sounds(Map<String, SoundEntry> entries, Predicate<String> knownSound)
			throws DungeonException {
		Map<SoundMoment, SoundSettings.Entry> sounds = new EnumMap<>(SoundMoment.class);
		for (Map.Entry<String, SoundEntry> entry : entries.entrySet()) {
			SoundMoment moment = SoundMoment.fromConfigKey(entry.getKey())
					.orElseThrow(() -> new DungeonException("sounds." + entry.getKey() + " is not a sound moment"));
			sounds.put(moment, entry.getValue().entry(moment));
		}
		SoundSettings settings = new SoundSettings(sounds);
		settings.checkKnown(knownSound);
		return settings;
	}

	private static Map<String, SoundEntry> entries(SoundSettings settings) {
		Map<String, SoundEntry> entries = new LinkedHashMap<>();
		for (SoundMoment moment : SoundMoment.values()) {
			entries.put(moment.configKey(), SoundEntry.of(settings.entry(moment)));
		}
		return entries;
	}

	// ---- helpers ----

	/** A table with a row for each Difficulty, whose codec is made from its defaults. */
	private static <T> MapCodec<Map<Difficulty, T>> byDifficulty(String key, Map<Difficulty, T> defaults,
			Function<T, Codec<T>> codec) {
		Codec<Map<Difficulty, T>> table = RecordCodecBuilder.create(i -> i.group(
				row(Difficulty.EASY, defaults, codec),
				row(Difficulty.NORMAL, defaults, codec),
				row(Difficulty.HARD, defaults, codec)
		).apply(i, (easy, normal, hard) -> Map.of(Difficulty.EASY, easy, Difficulty.NORMAL, normal, Difficulty.HARD, hard)));
		return withDefault(table, key, defaults);
	}

	private static <T> RecordCodecBuilder<Map<Difficulty, T>, T> row(Difficulty difficulty, Map<Difficulty, T> defaults,
			Function<T, Codec<T>> codec) {
		T fallback = defaults.get(difficulty);
		return withDefault(codec.apply(fallback), difficulty.configKey(), fallback).forGetter(table -> table.get(difficulty));
	}

	/** Like {@code fieldOf}, but says where the key is missing. */
	private static <T> MapCodec<T> required(Codec<T> codec, String key, String where) {
		return codec.optionalFieldOf(key).flatXmap(value -> value.map(DataResult::success)
						.orElseGet(() -> ConfigChecks.refuse(where + ": " + key + " is missing in a row")),
				value -> DataResult.success(Optional.of(value)));
	}

	@FunctionalInterface
	private interface Attempt<T> {
		T get() throws DungeonException;
	}

	private static <T> DataResult<T> attempt(Attempt<T> attempt) {
		try {
			return DataResult.success(attempt.get());
		} catch (DungeonException e) {
			return ConfigChecks.refuse(e.getMessage());
		}
	}
}
