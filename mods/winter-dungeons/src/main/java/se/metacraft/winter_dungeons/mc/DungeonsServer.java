package se.metacraft.winter_dungeons.mc;

import se.metacraft.winter_dungeons.core.board.DifficultyBoard;
import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.Dungeons;
import se.metacraft.winter_dungeons.core.queue.QueueCountdown;
import se.metacraft.winter_dungeons.core.queue.QueueSounds;
import se.metacraft.winter_dungeons.core.run.LeftOverRun;
import se.metacraft.winter_dungeons.core.run.Respawns;
import se.metacraft.winter_dungeons.core.run.RestartCancels;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.core.run.Runs;
import se.metacraft.winter_dungeons.core.run.Spectators;
import se.metacraft.winter_dungeons.core.setup.IncompleteRooms;
import se.metacraft.winter_dungeons.core.setup.Selection;
import se.metacraft.winter_dungeons.core.setup.ShowToggles;
import se.metacraft.winter_dungeons.mc.boss.KrampusBoss;
import se.metacraft.winter_dungeons.mc.bridge.Bridge;
import se.metacraft.winter_dungeons.mc.config.ConfigFile;
import se.metacraft.winter_dungeons.mc.dungeon.DungeonStore;
import se.metacraft.winter_dungeons.mc.maze.Maze;
import se.metacraft.winter_dungeons.mc.mob.SearchTurns;
import se.metacraft.winter_dungeons.mc.presents.Presents;
import se.metacraft.winter_dungeons.mc.rails.Rails;
import se.metacraft.winter_dungeons.mc.room.RoomPreparation;
import se.metacraft.winter_dungeons.mc.run.ActiveRunsData;
import se.metacraft.winter_dungeons.mc.run.RestartCancelsData;
import se.metacraft.winter_dungeons.mc.run.RunSpawns;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.storage.LevelResource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The mod's state for the running server (dedicated or integrated): all Dungeons, their storage
 * in {@code <world>/dungeons/}, the shared config from {@code config/dungeons.json}, the active Runs and
 * the Queue Zone countdowns (never saved).
 */
public final class DungeonsServer {
	/** One for the whole game: the config screen finds it. */
	private static final ConfigFile CONFIG = new ConfigFile(
			FabricLoader.getInstance().getConfigDir().resolve("dungeons.json"), Sounds::exists);

	private static DungeonsServer current;

	private final Dungeons dungeons = new Dungeons();
	private final DungeonStore store;
	private final Runs runs = new Runs(UUID::randomUUID);
	private final Map<String, QueueCountdown> countdowns = new HashMap<>();
	private final Map<String, DifficultyBoard> boards = new HashMap<>();
	private final Map<String, QueueSounds> queueSounds = new HashMap<>();
	private RestartCancels restartCancels = new RestartCancels();
	private final Map<UUID, RunSpawns> runSpawns = new HashMap<>();
	private final Map<UUID, KrampusBoss> bosses = new HashMap<>();
	private final Map<UUID, RunRooms> runRooms = new HashMap<>();
	private final Map<UUID, Rails> rails = new HashMap<>();
	private final Map<UUID, Bridge> bridges = new HashMap<>();
	private final Map<UUID, Maze> mazes = new HashMap<>();
	private final Map<UUID, Presents> presents = new HashMap<>();
	private final IncompleteRooms incompleteRooms = new IncompleteRooms();
	private final RoomPreparation preparation = new RoomPreparation();
	private final Set<ItemEntity> runItemsOnGround = new HashSet<>();
	private final List<Entity> leftOverEntities = new ArrayList<>();
	private final Spectators spectators = new Spectators();
	private final Respawns respawns = new Respawns();
	private final ShowToggles showToggles = new ShowToggles();
	private final Map<UUID, Selection> selections = new HashMap<>();
	private final Map<String, UUID> boardSigns = new HashMap<>();
	private final Set<UUID> tabTimers = new HashSet<>();
	private final SearchTurns searchTurns = new SearchTurns();

	private DungeonsServer(MinecraftServer server) {
		this.store = new DungeonStore(server.getWorldPath(LevelResource.ROOT).resolve("dungeons"));
	}

	static void start(MinecraftServer server) {
		DungeonsServer state = new DungeonsServer(server);
		state.loadConfigAtStartup();
		state.loadDungeons();
		state.cancelLeftOverRuns(server);
		Presents.cancelLeftOver(server);
		current = state;
	}

	/** The current board sign text display of each Dungeon, by lower-case name (not saved; see BoardSigns). */
	public Map<String, UUID> boardSigns() {
		return boardSigns;
	}

	/** Who has {@code /dungeon <name> show} on (not saved). */
	/** What admins have selected with the selector tool. */
	public Map<UUID, Selection> selections() {
		return selections;
	}

	public ShowToggles showToggles() {
		return showToggles;
	}

	static void stop() {
		current = null;
	}

	/** The state of the running server, or {@code null} outside server start and stop. */
	public static DungeonsServer current() {
		return current;
	}

	/** The state of the running server. Only valid between server start and stop. */
	public static DungeonsServer get() {
		if (current == null) {
			throw new IllegalStateException("Dungeons are not loaded (server not started)");
		}
		return current;
	}

	public Dungeons dungeons() {
		return dungeons;
	}

	public DungeonsConfig config() {
		return CONFIG.get();
	}

	public Runs runs() {
		return runs;
	}

	/** The Queue Zone countdown of a Dungeon, created on first use. */
	public QueueCountdown countdown(Dungeon dungeon) {
		return countdowns.computeIfAbsent(key(dungeon.name()), k -> new QueueCountdown());
	}

	/** The Queue Zone sound edges (countdown start, blocked) of a Dungeon, created on first use. Not saved. */
	public QueueSounds queueSounds(Dungeon dungeon) {
		return queueSounds.computeIfAbsent(key(dungeon.name()), k -> new QueueSounds());
	}

	/** The Difficulty Board state (selected difficulty) of a Dungeon, created on first use. Not saved. */
	public DifficultyBoard board(Dungeon dungeon) {
		return boards.computeIfAbsent(key(dungeon.name()), k -> new DifficultyBoard());
	}

	/** The difficulty the next Run of this Dungeon will use, as chosen on its Difficulty Board. */
	public Difficulty selectedDifficulty(Dungeon dungeon) {
		return board(dungeon).selected();
	}

	/** Trigger and scaling state of each active Run, by Run ID (not saved: Runs are never resumed). */
	public Map<UUID, RunSpawns> runSpawns() {
		return runSpawns;
	}

	/** The Boss of each active Run that has one, by Run ID (not saved). */
	public Map<UUID, KrampusBoss> bosses() {
		return bosses;
	}

	/** The Rooms of each active Run, by Run ID (not saved). */
	public Map<UUID, RunRooms> runRooms() {
		return runRooms;
	}

	/** Room 1 of each active Run that has it, by Run ID (not saved). */
	public Map<UUID, Rails> rails() {
		return rails;
	}

	/** Room 2 of each active Run that has it, by Run ID (not saved). */
	public Map<UUID, Bridge> bridges() {
		return bridges;
	}

	/** Room 3 of each active Run that has it, by Run ID (not saved). */
	public Map<UUID, Maze> mazes() {
		return mazes;
	}

	/** The presents of each active Run that has some, by Run ID (the count is saved, see PresentsData). */
	public Map<UUID, Presents> presents() {
		return presents;
	}

	/** Which ops know of Dungeons that let nobody in (not saved). */
	public IncompleteRooms incompleteRooms() {
		return incompleteRooms;
	}

	/** Getting the Rooms ready for the next Run (not saved). */
	public RoomPreparation preparation() {
		return preparation;
	}

	/** Where Dungeon setups and Variant templates are kept. */
	public DungeonStore store() {
		return store;
	}

	/** The loaded Run items lying on the ground (not saved; see RunItems). */
	public Set<ItemEntity> runItemsOnGround() {
		return runItemsOnGround;
	}

	/** Entities of ended Runs found while loading, to be removed next tick (see RunEntities). */
	public List<Entity> leftOverEntities() {
		return leftOverEntities;
	}

	/** Who each fallen Participant is spectating (not saved). */
	public Spectators spectators() {
		return spectators;
	}

	/** Whose names had a Run's time in the tab list at the last refresh (not saved). */
	public Set<UUID> tabTimers() {
		return tabTimers;
	}

	/** Which mobs may look for a way when (not saved). */
	public SearchTurns searchTurns() {
		return searchTurns;
	}

	/** When each fallen Participant fell, for the 30-second respawn (not saved). */
	public Respawns respawns() {
		return respawns;
	}

	/**
	 * Participants of Runs that were cancelled at startup (left active by a stop or crash) or stopped by an admin
	 * while they were offline, and haven't logged in since. Call {@link #saveRestartCancels} after changing it.
	 */
	public RestartCancels restartCancels() {
		return restartCancels;
	}

	public void saveRestartCancels(MinecraftServer server) {
		RestartCancelsData.get(server).set(restartCancels);
	}

	/** Writes a Dungeon's setup to its file. Call after every change. */
	public void save(Dungeon dungeon) {
		store.save(dungeon);
	}

	public Dungeon delete(String name) throws DungeonException {
		Dungeon removed = dungeons.delete(name, runs);
		countdowns.remove(key(removed.name()));
		boards.remove(key(removed.name()));
		queueSounds.remove(key(removed.name()));
		showToggles.dungeonDeleted(removed.name());
		store.delete(removed.name());
		return removed;
	}

	/** Re-reads {@code config/dungeons.json}; on error (also an unknown sound id) keeps the old config and throws. */
	public void reloadConfig() throws DungeonException {
		CONFIG.load();
	}

	/**
	 * Runs still in world data were active when the server stopped or crashed. They are never resumed: each is
	 * ended as Cancelled here (its Dungeon is unlocked because it never enters {@link Runs}), its Participants
	 * are told on next login, and its mobs are released by {@code RunMobs.onEntityLoad} when they load.
	 */
	private void cancelLeftOverRuns(MinecraftServer server) {
		restartCancels = RestartCancelsData.get(server).load();
		ActiveRunsData data = ActiveRunsData.get(server);
		List<LeftOverRun> leftOvers = data.runs().stream()
				.map(saved -> new LeftOverRun(saved.runId(), saved.dungeon(), saved.participants()))
				.toList();
		if (leftOvers.isEmpty()) {
			return;
		}
		for (LeftOverRun run : restartCancels.cancelAtStartup(leftOvers)) {
			DungeonsMod.LOGGER.warn("Run {} of {} ended: CANCELLED (the server stopped during it); {} Participant(s)"
					+ " will be sent out on their next login", run.runId(), run.dungeonName(), run.participants().size());
		}
		data.set(List.of());
		saveRestartCancels(server);
	}

	private static String key(String name) {
		return name.toLowerCase(Locale.ROOT);
	}

	private void loadConfigAtStartup() {
		try {
			CONFIG.load();
		} catch (DungeonException e) {
			DungeonsMod.LOGGER.error("{} - using the last good settings, or else the defaults, until it is fixed and /dungeon reload is run",
					e.getMessage());
		}
	}

	private void loadDungeons() {
		DungeonStore.LoadResult loaded = store.loadAll();
		loaded.problems().forEach(problem -> DungeonsMod.LOGGER.error("Skipped Dungeon file {}", problem));
		for (Dungeon dungeon : loaded.dungeons()) {
			try {
				dungeons.add(dungeon);
			} catch (DungeonException e) {
				DungeonsMod.LOGGER.error("Skipped Dungeon {}: {}", dungeon.name(), e.getMessage());
			}
		}
		DungeonsMod.LOGGER.info("Loaded {} Dungeon(s)", dungeons.all().size());
	}
}
