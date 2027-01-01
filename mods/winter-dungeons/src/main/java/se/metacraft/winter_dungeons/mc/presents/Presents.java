package se.metacraft.winter_dungeons.mc.presents;

import com.mojang.math.Transformation;
import se.metacraft.winter_dungeons.core.dungeon.ValleyLayout;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.ReachableSpots;
import se.metacraft.winter_dungeons.core.presents.PresentsResult;
import se.metacraft.winter_dungeons.core.presents.PresentsRun;
import se.metacraft.winter_dungeons.core.presents.PresentsTally;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomsConfig;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunEnd;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.mixin.DisplayAccessor;
import se.metacraft.winter_dungeons.mc.mixin.ItemDisplayAccessor;
import se.metacraft.winter_dungeons.mc.room.AreaBuild;
import se.metacraft.winter_dungeons.mc.room.AreaSnapshot;
import se.metacraft.winter_dungeons.mc.room.RoomGround;
import se.metacraft.winter_dungeons.mc.run.Participants;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.RunEntities;
import se.metacraft.winter_dungeons.mc.run.RunScores;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/**
 * The presents of one Run (SPEC.md section 16; rules in {@link PresentsRun}). Only displays stand for them in the world,
 * where Participants are near: touching is decided by position, so nothing depends on chunks or entities.
 */
public final class Presents {
	private static final int SHOW_TICKS = 10;
	private static final int KEEP_TICKS = 20;
	/** How close a Participant has to be for a present to be shown. */
	private static final double SHOWN = 64;
	private static final float SIZE = 0.5f;
	private static final float HEIGHT = 0.42f;
	private static final float RIBBON = 0.12f;
	/** How far the ribbon stands out. */
	private static final float OUT = 0.03f;
	private static final List<Item> PAPERS = List.of(Items.CONCRETE.red(), Items.CONCRETE.green(), Items.CONCRETE.blue(),
			Items.CONCRETE.white());

	private final Run run;
	private final RoomsConfig config;
	private final PresentsRun rules;
	private final Random random = new Random();
	/** The displays of each present that is shown. */
	private final Map<Integer, List<Display>> shown = new HashMap<>();
	/** The castle's spots; {@code null} until its chunks were loaded, then searched off the server thread. */
	private CompletableFuture<ReachableSpots> castleSpots;

	private Presents(Run run, RoomsConfig config, Map<Room, Integer> counts) {
		this.run = run;
		this.config = config;
		this.rules = new PresentsRun(counts);
	}

	/**
	 * At Run start, after the Rooms. There are only presents where there is a tree to turn them in at. In the Snowy
	 * Valley there are 10 in all (user, 2026-12-12): village, the castle's basin past the bridge, and maze; elsewhere
	 * each Room gets the party's number from the config.
	 */
	public static void start(MinecraftServer server, Run run, RunRooms rooms) {
		RoomsConfig config = DungeonsServer.get().config().rooms();
		if (rooms.maze().isEmpty()) {
			return;
		}
		Map<Room, Integer> counts = new java.util.EnumMap<>(Room.class);
		if (isValley(run)) {
			if (rooms.has(Room.RAILS)) {
				counts.put(Room.RAILS, ValleyLayout.VILLAGE_PRESENTS);
			}
			counts.put(Room.BRIDGE, ValleyLayout.BRIDGE_PRESENTS);
			counts.put(Room.MAZE, ValleyLayout.MAZE_PRESENTS);
		} else {
			int perRoom = config.party(run.participants().size()).presents();
			rooms.all().forEach(room -> counts.put(room, perRoom));
		}
		if (counts.values().stream().allMatch(count -> count == 0)) {
			return;
		}
		Presents presents = new Presents(run, config, counts);
		DungeonsServer.get().presents().put(run.id(), presents);
		rooms.bridge().ifPresent(bridge -> presents.place(server, Room.BRIDGE,
				PresentsRun.choose(bridge.presents(), presents.rules.count(Room.BRIDGE), presents.random)));
		presents.record(server);
	}

	private static boolean isValley(Run run) {
		return run.start() != null && ValleyLayout.DIMENSION.equals(run.start().dimension());
	}

	/** Records how the Run ended. The displays are Run entities. */
	public static void runEnded(MinecraftServer server, RunEnd end) {
		if (DungeonsServer.get().presents().remove(end.run().id()) == null) {
			return;
		}
		PresentsData.change(server, ledger -> ledger.ended(end.run().id(), end.cause(), System.currentTimeMillis())
				.ifPresent(Presents::log));
	}

	/** At server start. */
	public static void cancelLeftOver(MinecraftServer server) {
		if (!PresentsData.ledger(server).active().isEmpty()) {
			PresentsData.change(server, ledger -> ledger.cancelLeftOver(System.currentTimeMillis()).forEach(Presents::log));
		}
	}

	private static void log(PresentsResult result) {
		DungeonsMod.LOGGER.info("Run {} of {}: presents {}", result.tally().runId(), result.tally().dungeon(),
				result.describe());
	}

	public static Optional<Presents> of(Run run) {
		return Optional.ofNullable(DungeonsServer.get().presents().get(run.id()));
	}

	/** How many were put under the tree. */
	public int turnedIn() {
		return rules.turnedIn();
	}

	/** How many there were to find. */
	public int offered() {
		return rules.offered();
	}

	/** How many were found but not turned in. */
	public int carried() {
		return rules.carried();
	}

	/** For the action bar. */
	public String counter() {
		return rules.counter();
	}

	/** {@code the party carries no presents (5/16 are turned in)}. */
	public String nothingCarried() {
		return "the party carries no presents (" + rules.turnedIn() + "/" + rules.offered() + " are turned in)";
	}

	/** Call once per server tick, after the Rooms. */
	public static void tick(MinecraftServer server) {
		for (Presents presents : List.copyOf(DungeonsServer.get().presents().values())) {
			RunRooms rooms = DungeonsServer.get().runRooms().get(presents.run.id());
			if (rooms != null) {
				presents.tick(server, rooms);
			}
		}
	}

	private void tick(MinecraftServer server, RunRooms rooms) {
		placeOnReachableSpots(server, rooms);
		Map<UUID, Point> living = new LinkedHashMap<>();
		for (ServerPlayer player : Participants.living(server, run)) {
			living.put(player.getUUID(), RunController.positionOf(player));
		}
		List<PresentsRun.Collected> collected = rules.tick(living);
		if (!collected.isEmpty()) {
			collected.forEach(c -> collected(server, c));
			record(server);
		}
		if (server.getTickCount() % SHOW_TICKS == 0) {
			show(server);
		}
	}

	// ---- placing ----

	private void placeOnReachableSpots(MinecraftServer server, RunRooms rooms) {
		Set<Room> waiting = rules.waiting();
		if (waiting.contains(Room.MAZE)) {
			// Hidden in the maze, to be found rather than stumbled upon.
			Optional.ofNullable(DungeonsServer.get().mazes().get(run.id())).ifPresent(maze ->
					maze.hiddenPresentSpots(server, rules.count(Room.MAZE), config.presentSpacing(), random)
							.ifPresent(spots -> placeAt(server, Room.MAZE, spots, maze.tree().dimension())));
		}
		if (waiting.contains(Room.BRIDGE) && !rooms.has(Room.BRIDGE) && isValley(run)) {
			placeInCastle(server);
		}
		if (waiting.contains(Room.RAILS)) {
			Optional.ofNullable(DungeonsServer.get().rails().get(run.id())).ifPresent(rails ->
					rails.presentSpots(server, rooms).ifPresent(spots -> placeOn(server, Room.RAILS, spots, at -> true,
							rooms.variant(Room.RAILS).orElseThrow().slot().dimension())));
		}
	}

	private void placeOn(MinecraftServer server, Room room, ReachableSpots spots, Predicate<Cell> allowed, String dimension) {
		placeAt(server, room, spots.chooseAll(rules.count(room), config.presentSpacing(), allowed, random), dimension);
	}

	/** The castle's basin past the bridge (the Valley has no Bridge Room): once its chunks are loaded. */
	private void placeInCastle(MinecraftServer server) {
		BlockBox area = ValleyLayout.CASTLE_AREA;
		ServerLevel level = RunController.level(server, area.dimension());
		if (level == null) {
			return;
		}
		if (castleSpots != null) {
			if (castleSpots.isDone()) {
				placeOn(server, Room.BRIDGE, castleSpots.join(), at -> true, area.dimension());
			}
			return;
		}
		if (server.getTickCount() % KEEP_TICKS == 0) {
			AreaBuild.chunksOf(area).forEach(at -> level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, at, 1));
		}
		if (!AreaBuild.isLoaded(level, area)) {
			return;
		}
		BlockLocation entry = ValleyLayout.CASTLE_ENTRY;
		RoomGround ground = new RoomGround(new AreaSnapshot(level, area), area);
		castleSpots = CompletableFuture.supplyAsync(() -> ReachableSpots.search(ground,
				new Cell(entry.x(), entry.y(), entry.z())), Util.backgroundExecutor());
	}

	private void placeAt(MinecraftServer server, Room room, List<Cell> spots, String dimension) {
		place(server, room, spots.stream().map(at -> new Point(dimension, at.x() + 0.5, at.y(), at.z() + 0.5, 0f, 0f))
				.toList());
		record(server);
	}

	private void place(MinecraftServer server, Room room, List<Point> places) {
		int wanted = rules.count(room);
		rules.place(room, places);
		if (places.size() < wanted) {
			RunController.warnOps(server, run.dungeonName() + ": Room " + room.displayName() + " has only " + places.size()
					+ " of " + wanted + " presents (too few spots)");
		}
	}

	// ---- collecting and turning in ----

	private void collected(MinecraftServer server, PresentsRun.Collected collected) {
		RunScores.presentFound(run.id(), collected.player());
		hide(collected.present().id());
		Point at = collected.present().at();
		ServerLevel level = RunController.level(server, at.dimension());
		if (level != null) {
			Sounds.playAt(level, at.x(), at.y(), at.z(), run, SoundMoment.PRESENT_COLLECTED);
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x(), at.y() + 0.3, at.z(), 12, 0.3, 0.3, 0.3, 0);
		}
	}

	/** A living Participant right-clicked the tree. Returns whether the party carried any. */
	public boolean turnIn(ServerPlayer player) {
		int count = rules.turnIn();
		if (count == 0) {
			return false;
		}
		MinecraftServer server = player.level().getServer();
		record(server);
		Sounds.playAt(player.level(), player.getX(), player.getY(), player.getZ(), run, SoundMoment.PRESENTS_TURNED_IN);
		Participants.tell(server, run, player.getName().getString() + " put " + (count == 1 ? "a present" : count + " presents")
				+ " under the tree (" + rules.turnedIn() + "/" + rules.offered() + ")");
		return true;
	}

	private void record(MinecraftServer server) {
		PresentsData.change(server, ledger -> ledger.update(PresentsTally.of(run, rules)));
	}

	// ---- what is seen ----

	private void show(MinecraftServer server) {
		List<ServerPlayer> online = Participants.online(server, run);
		for (PresentsRun.Present present : rules.lying()) {
			Point at = present.at();
			ServerLevel level = RunController.level(server, at.dimension());
			boolean near = level != null && level.isLoaded(BlockPos.containing(at.x(), at.y(), at.z())) && online.stream()
					.anyMatch(player -> player.level() == level && player.distanceToSqr(at.x(), at.y(), at.z()) <= SHOWN * SHOWN);
			boolean whole = shown.containsKey(present.id()) && shown.get(present.id()).stream().noneMatch(Entity::isRemoved);
			if (!near || !whole) {
				hide(present.id());
			}
			if (near && !whole) {
				shown.put(present.id(), wrap(level, present));
			}
		}
	}

	private void hide(int present) {
		Optional.ofNullable(shown.remove(present)).ifPresent(displays -> displays.forEach(Entity::discard));
	}

	/** Wrapping paper, two ribbons around it and a bow, all of vanilla blocks. */
	private List<Display> wrap(ServerLevel level, PresentsRun.Present present) {
		Item paper = PAPERS.get(present.id() % PAPERS.size());
		Item ribbon = Items.GOLD_BLOCK;
		List<Display> displays = new ArrayList<>();
		displays.add(block(level, present.at(), paper, SIZE, HEIGHT, SIZE, 0));
		displays.add(block(level, present.at(), ribbon, SIZE + OUT, HEIGHT + OUT, RIBBON, 0));
		displays.add(block(level, present.at(), ribbon, RIBBON, HEIGHT + OUT, SIZE + OUT, 0));
		displays.add(block(level, present.at(), ribbon, 2 * RIBBON, RIBBON, 2 * RIBBON, HEIGHT));
		return displays;
	}

	private Display block(ServerLevel level, Point at, Item item, float x, float y, float z, float above) {
		Display.ItemDisplay display = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
		((ItemDisplayAccessor) display).dungeons$setItemStack(new ItemStack(item));
		((DisplayAccessor) display).dungeons$setTransformation(new Transformation(new Vector3f(0, above + y / 2, 0),
				new Quaternionf(), new Vector3f(x, y, z), new Quaternionf()));
		display.snapTo(at.x(), at.y(), at.z(), 0f, 0f);
		RunEntities.add(level, display, run.id());
		return display;
	}
}
