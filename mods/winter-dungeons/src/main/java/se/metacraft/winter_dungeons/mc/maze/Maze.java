package se.metacraft.winter_dungeons.mc.maze;

import com.google.gson.JsonParser;
import se.metacraft.winter_dungeons.core.boss.MinionKind;
import se.metacraft.winter_dungeons.core.boss.MobScaling;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.geometry.HiddenSpots;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.ReachableSpots;
import se.metacraft.winter_dungeons.core.maze.MazeConfig;
import se.metacraft.winter_dungeons.core.maze.MazeDifficulty;
import se.metacraft.winter_dungeons.core.maze.MazeGeometry;
import se.metacraft.winter_dungeons.core.maze.MazeLayout;
import se.metacraft.winter_dungeons.core.maze.MazePlaces;
import se.metacraft.winter_dungeons.core.maze.MazeRun;
import se.metacraft.winter_dungeons.core.maze.MazeSettings;
import se.metacraft.winter_dungeons.core.maze.PreparedMaze;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomParty;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunMobTag;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.core.util.Throttle;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.boss.KrampusProps;
import se.metacraft.winter_dungeons.mc.minion.KrampusMinion;
import se.metacraft.winter_dungeons.mc.minion.KrampusMinions;
import se.metacraft.winter_dungeons.mc.minion.MinionHost;
import se.metacraft.winter_dungeons.mc.presents.Presents;
import se.metacraft.winter_dungeons.mc.room.AreaBuild;
import se.metacraft.winter_dungeons.mc.room.AreaSnapshot;
import se.metacraft.winter_dungeons.mc.room.RoomController;
import se.metacraft.winter_dungeons.mc.room.RoomGround;
import se.metacraft.winter_dungeons.mc.room.VariantTemplate;
import se.metacraft.winter_dungeons.mc.run.Participants;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.RunItems;
import se.metacraft.winter_dungeons.mc.run.RunJournalData;
import se.metacraft.winter_dungeons.mc.run.RunMobs;
import se.metacraft.winter_dungeons.mc.run.RunScores;
import se.metacraft.winter_dungeons.mc.run.StoryTeller;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import se.metacraft.winter_dungeons.mc.util.Look;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Stream;

/** Room 4 in one Run (SPEC.md section 16; rules in {@link MazeRun}): ornaments, the tree, the door and the mobs. */
public final class Maze implements MinionHost {
	private static final int KEEP_TICKS = 20;
	private static final int MOB_TICKS = 5;
	/** A whole party teleported into the middle mustn't cost a long tick. */
	private static final int MOST_AT_ONCE = 2;
	/** Looking for whoever could see a mob appear takes many rays: at most this many places each tick, in turn. */
	private static final int MOST_LOOKED_AT = 2;
	/** Ticks until a place somebody could see is looked at again. */
	private static final int LOOK_AGAIN_TICKS = 5;
	/** One click on the tree mustn't count several times. */
	private static final int USE_TICKS = 10;
	/** From how far somebody might see a mob appear. */
	private static final double SIGHT = 128;
	private static final double MINION_SIGHT = 32;
	/** How long a minion goes on after somebody it doesn't see any more, in ticks. */
	private static final int MINION_MEMORY = 160;
	/** How much bigger than its type says a cube mob can be. */
	private static final int BIGGEST_CUBE = 4;
	private static final String ORNAMENTS = "/dungeons/ornaments.json";
	private static List<String> ornamentModels;

	private final Run run;
	private final PreparedMaze maze;
	private final MazeRun rules;
	private final MobScaling scaling;
	private final List<Cell> ornaments;
	/** Where mobs haven't appeared yet. */
	/** Each of the maze's spread-out mob places gets a pack of 1 to this many (user, 2026-12-12). */
	private static final int MOST_PACK = 3;
	private final List<MazePlaces.Mob> waiting;
	/** When those that couldn't appear may be looked at again. */
	private final Map<MazePlaces.Mob, Integer> lookAgainAt = new HashMap<>();
	/** Those that are there, with where they appeared: they aren't saved, so ones whose chunk unloads have to come back. */
	private final Map<KrampusMinion, MazePlaces.Mob> minions = new LinkedHashMap<>();
	/** The rooms and other pieces a living Participant has been in: no mob appears there any more (user, 2026-12-28). */
	private final Set<MazeLayout.Placed> visited = new HashSet<>();
	private final KrampusProps props = new KrampusProps();
	private final CompletableFuture<VariantTemplate> treeAfter;
	private final Throttle<UUID> used = new Throttle<>(USE_TICKS);
	private final Random random = new Random();
	/** Whom the minions can fight, as of that tick: they all ask every tick. */
	private List<ServerPlayer> fighters = List.of();
	private int fightersAt = -1;
	private boolean ornamentsLie;
	private boolean treeSwapped;
	private boolean over;
	/** Where presents go; {@code null} until the grid was loaded, then worked out off the server thread. */
	private CompletableFuture<List<Cell>> presentSpots;

	private Maze(MinecraftServer server, Run run, PreparedMaze maze) {
		DungeonsServer state = DungeonsServer.get();
		MazeConfig config = state.config().rooms().maze();
		RoomParty party = state.config().rooms().party(run.participants().size());
		MazeSettings settings = maze.plan().settings();
		this.run = run;
		this.maze = maze;
		MazeDifficulty difficulty = config.difficulty(run.difficulty());
		int ornamentCount = party.ornaments() + difficulty.extraOrnaments();
		this.rules = new MazeRun(ornamentCount, config);
		this.scaling = MobScaling.of(state.config(), run.difficulty(), run.participants().size());
		this.ornaments = MazePlaces.ornaments(maze.layout(), ornamentCount,
				difficulty.farthestOrnament(party.farthestOrnament()), config.ornamentSpacing(), random).stream()
				.map(maze.layout()::spot).toList();
		List<MazePlaces.MobType> types = settings.mobsOrDefault().stream()
				.flatMap(mob -> mobSize(server, mob.type()).stream()
						.map(size -> new MazePlaces.MobType(mob.type(), mob.weight(), size))).toList();
		int wanted = settings.mobCount() == 0 || types.isEmpty() ? 0 : scaling.count(settings.mobCount());
		// Rooms get theirs on top, scaled the same way; only as many as a room has cells.
		int perRoom = settings.mobCount() == 0 || types.isEmpty() || config.roomMobs() == 0 ? 0
				: Math.min(MazeConfig.MOST_ROOM_MOBS, scaling.count(config.roomMobs()));
		this.waiting = new ArrayList<>(MazePlaces.mobs(maze.layout(), wanted, perRoom, types, config.mobSpacing(),
				config.mobStarterWalk(), MOST_PACK, random));
		String tree = settings.globe().orElseThrow().globe().tree();
		this.treeAfter = CompletableFuture.supplyAsync(() -> MazePieces.template(tree, server.getFixerUpper()),
				Util.backgroundExecutor());
		DungeonsMod.LOGGER.info("Run {} of {}: maze with {} ornament(s) and {} mob(s) ({} packs of 1-" + MOST_PACK
						+ " + {} per room wanted)",
				run.id(), run.dungeonName(), ornaments.size(), waiting.size(), wanted, perRoom);
	}

	/** Register after {@code Spectating.init()}, so fallen spectators can't use the tree. */
	public static void init() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> player instanceof ServerPlayer user
				? use(user, hand, hit.getBlockPos()) : InteractionResult.PASS);
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> player instanceof ServerPlayer user
				&& AreaBuild.isDecoration(entity) ? use(user, hand, entity.blockPosition()) : InteractionResult.PASS);
	}

	/** At Run start, once the Run's maze is known. */
	public static void start(MinecraftServer server, Run run, RunRooms rooms) {
		rooms.maze().ifPresent(maze -> {
			Maze started = new Maze(server, run, maze);
			DungeonsServer.get().mazes().put(run.id(), started);
			// All of them count for the rank, also those nobody came near.
			RunScores.expectMobs(run.id(), started.waiting.size());
		});
	}

	/** Mobs, ornaments and the tree's decoration go by their tags, the tree's blocks and the door with the journal. */
	public static void runEnded(Run run) {
		Maze maze = DungeonsServer.get().mazes().remove(run.id());
		if (maze != null) {
			maze.over = true;
			maze.props.clear();
		}
	}

	/** Call once per server tick. */
	public static void tick(MinecraftServer server) {
		for (Maze maze : List.copyOf(DungeonsServer.get().mazes().values())) {
			RunRooms rooms = DungeonsServer.get().runRooms().get(maze.run.id());
			ServerLevel level = maze.level(server);
			if (rooms != null && level != null) {
				maze.tick(server, level, rooms);
			}
		}
	}

	private void tick(MinecraftServer server, ServerLevel level, RunRooms rooms) {
		long now = server.getTickCount();
		boolean cleared = rooms.isCleared(Room.MAZE);
		rooms.setObjective(Room.MAZE, rules.objective());
		MazeSettings story = maze.plan().settings();
		StoryTeller.mazeTick(server, run, java.util.stream.Stream.of(story.globeBox(), story.box())
				.filter(java.util.Objects::nonNull).toList());
		if (!ornamentsLie) {
			placeOrnaments(level, now);
		}
		if (cleared) {
			if (now % KEEP_TICKS == 0 || !treeSwapped) {
				keepLoaded(level, tree());
			}
			if (!treeSwapped && treeAfter.isDone() && AreaBuild.isLoaded(level, tree())) {
				swapTree(level);
			}
		} else {
			if (now % MOB_TICKS == 0) {
				bringBackLost();
			}
			noteVisited(server);
			if (!waiting.isEmpty()) {
				letMobsAppear(server, level);
			}
		}
		props.tick(level, fighters(level));
	}

	// ---- for presents ----

	/**
	 * Where presents lie: hidden, to be found rather than stumbled upon (user, 2026-12-05), where one can walk to from the
	 * globe's hall. Empty until the grid is loaded (it is kept loaded meanwhile) and the search, off the server thread, is
	 * done; call every tick until then.
	 */
	public Optional<List<Cell>> hiddenPresentSpots(MinecraftServer server, int count, double spacing, Random random) {
		ServerLevel level = level(server);
		if (presentSpots == null && level != null) {
			keepLoaded(level, box());
			if (AreaBuild.isLoaded(level, box())) {
				RoomGround ground = new RoomGround(new AreaSnapshot(level, box()), box());
				presentSpots = CompletableFuture.supplyAsync(() -> {
					ReachableSpots spots = ReachableSpots.search(ground, maze.layout().spot(maze.layout().starter()
							.cell(maze.layout().geometry().design().gridCells())));
					return HiddenSpots.choose(spots, ground, MazePlaces.presentPlaces(maze.layout()), count, spacing,
							this::isFreeForPresents, random);
				}, Util.backgroundExecutor());
			}
		}
		return Optional.ofNullable(presentSpots).filter(CompletableFuture::isDone).map(CompletableFuture::join);
	}

	/** Whether a present may lie there: not on an ornament, nor in the exit's door. */
	boolean isFreeForPresents(Cell at) {
		String dimension = tree().dimension();
		return !ornaments.contains(at) && !maze.plan().gate().contains(dimension, at.x(), at.y(), at.z());
	}

	/** Where the tree stands. */
	public BlockBox tree() {
		return maze.plan().settings().tree();
	}

	private BlockBox box() {
		return maze.plan().settings().box();
	}

	/**
	 * Where the ornaments of somebody who fell (or left) there go (user, 2026-12-12): the middle of the maze's room,
	 * or of the piece, they were in. Empty outside the maze's grid.
	 */
	public Optional<Point> middleOfPieceAt(Point at) {
		if (!maze.layout().geometry().grid().contains(at)) {
			return Optional.empty();
		}
		return maze.layout().middleOfPieceAt((int) Math.floor(at.x()), (int) Math.floor(at.z()))
				.map(spot -> new Point(at.dimension(), spot.x() + 0.5, spot.y(), spot.z() + 0.5, 0f, 0f));
	}

	private boolean covers(String dimension, BlockPos pos) {
		return Stream.concat(maze.plan().settings().areas().stream(), Stream.of(maze.plan().gate()))
				.anyMatch(box -> box.contains(dimension, pos.getX(), pos.getY(), pos.getZ()));
	}

	/** Everything that happens when a living Participant right-clicks the tree, also after the Room is cleared. */
	private void useTree(ServerPlayer player, RunRooms rooms) {
		boolean ornaments = turnInOrnaments(player, rooms);
		Optional<Presents> presents = Presents.of(run);
		boolean turnedIn = presents.map(p -> p.turnIn(player)).orElse(false);
		if (turnedIn) {
			sparkle(player.level(), 30);
		}
		if (!ornaments && !turnedIn) {
			tellNothingCarried(player, rooms, presents);
		}
	}

	private void tellNothingCarried(ServerPlayer player, RunRooms rooms, Optional<Presents> presents) {
		List<String> hints = new ArrayList<>();
		if (!rooms.isCleared(Room.MAZE)) {
			hints.add("you carry no ornaments (" + rules.turnedIn() + "/" + rules.ornaments() + " are on the tree)");
		}
		presents.ifPresent(p -> hints.add(p.nothingCarried()));
		if (!hints.isEmpty()) {
			String hint = String.join(" and ", hints);
			player.sendSystemMessage(Look.of(run.dungeonName())
					.message(Character.toUpperCase(hint.charAt(0)) + hint.substring(1)));
		}
	}

	// ---- ornaments and the tree ----

	private void placeOrnaments(ServerLevel level, long now) {
		BlockBox box = box();
		if (now % KEEP_TICKS == 0) {
			keepLoaded(level, box);
		}
		if (!AreaBuild.isLoaded(level, box)) {
			return;
		}
		ornamentsLie = true;
		for (Cell at : ornaments) {
			ItemEntity item = new ItemEntity(level, at.x() + 0.5, at.y() + 0.1, at.z() + 0.5, ornament(random), 0, 0, 0);
			item.setNoPickUpDelay();
			level.addFreshEntity(item); // RunItems makes it last
		}
	}

	/** One of the user's ornament models, at random; without the resource pack a heart of the sea. */
	private ItemStack ornament(Random random) {
		ItemStack stack = new ItemStack(Items.HEART_OF_THE_SEA);
		stack.set(DataComponents.ITEM_NAME, Look.of(run.dungeonName()).value("Ornament"));
		List<String> models = ornamentModels();
		if (models.isEmpty()) {
			stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		} else {
			stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE,
					models.get(random.nextInt(models.size()))));
		}
		return RunItems.mark(stack, run.id(), Room.MAZE);
	}

	/** What {@code tools/ornaments/convert.py} wrote: item models under {@code assets/dungeons/items/}. */
	private static synchronized List<String> ornamentModels() {
		if (ornamentModels == null) {
			try (InputStream in = Maze.class.getResourceAsStream(ORNAMENTS)) {
				List<String> models = new ArrayList<>();
				if (in != null) {
					JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()
							.getAsJsonArray("models").forEach(model -> models.add(model.getAsString()));
				}
				ornamentModels = List.copyOf(models);
			} catch (IOException | RuntimeException e) {
				DungeonsMod.LOGGER.error("Can't read {}; ornaments look like hearts of the sea", ORNAMENTS, e);
				ornamentModels = List.of();
			}
		}
		return ornamentModels;
	}

	/** Right-clicks on the tree do nothing but this. */
	private static InteractionResult use(ServerPlayer player, InteractionHand hand, BlockPos pos) {
		DungeonsServer state = DungeonsServer.get();
		Maze maze = state.runs().runOf(player.getUUID()).map(run -> state.mazes().get(run.id())).orElse(null);
		if (maze == null || !maze.tree().contains(RunController.dimensionOf(player), pos.getX(), pos.getY(), pos.getZ())) {
			return InteractionResult.PASS;
		}
		MinecraftServer server = player.level().getServer();
		RunRooms rooms = state.runRooms().get(maze.run.id());
		if (hand != InteractionHand.MAIN_HAND || rooms == null
				|| !Participants.status(server, maze.run, player.getUUID()).living()
				|| !maze.used.allows(player.getUUID(), server.getTickCount())) {
			return InteractionResult.FAIL;
		}
		maze.useTree(player, rooms);
		return InteractionResult.SUCCESS_SERVER;
	}

	/** Returns whether they carried any. */
	private boolean turnInOrnaments(ServerPlayer player, RunRooms rooms) {
		if (rooms.isCleared(Room.MAZE)) {
			return false;
		}
		MinecraftServer server = player.level().getServer();
		int count = RunItems.takeFrom(player, run.id(), Room.MAZE).stream().mapToInt(ItemStack::getCount).sum();
		if (count == 0) {
			return false;
		}
		boolean all = rules.turnIn(count);
		sound(player, SoundMoment.ORNAMENTS_TURNED_IN);
		sparkle(player.level(), 10 * count);
		Participants.tell(server, run, player.getName().getString() + " hung " + (count == 1 ? "an ornament" : count + " ornaments")
				+ " on the tree (" + rules.turnedIn() + "/" + rules.ornaments() + ")");
		if (all) {
			StoryTeller.santa(server, run, "The tree is fully decorated! The door out of the maze is open - hurry on!");
			sound(player, SoundMoment.ORNAMENTS_COMPLETE);
			RoomController.clear(server, run, Room.MAZE); // the tree follows
		}
		return true;
	}

	private void sound(ServerPlayer at, SoundMoment moment) {
		Sounds.playAt(at.level(), at.getX(), at.getY(), at.getZ(), run, moment);
	}

	private void sparkle(ServerLevel level, int count) {
		BlockBox tree = tree();
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, true, true, (tree.minX() + tree.maxX() + 1) / 2.0,
				(tree.minY() + tree.maxY() + 1) / 2.0, (tree.minZ() + tree.maxZ() + 1) / 2.0, count, tree.size().x() / 3.0,
				tree.size().y() / 3.0, tree.size().z() / 3.0, 0);
	}

	/**
	 * The after tree's blocks other than air go over the before tree; they come back with the journal (and the globe is
	 * built anew before the next Run). Its decoration belongs to the Run.
	 */
	private void swapTree(ServerLevel level) {
		treeSwapped = true;
		VariantTemplate template;
		try {
			template = treeAfter.join();
		} catch (CompletionException e) {
			DungeonsMod.LOGGER.error("Can't read the after tree of {}", run.dungeonName(), e.getCause());
			RunController.warnOps(level.getServer(), run.dungeonName() + ": the maze's after tree can't be read");
			return;
		}
		MazeGeometry.GlobePlace globe = maze.plan().settings().globe().orElseThrow();
		MazePieces.Turned after = new MazePieces.Turned(template, globe.turn());
		BlockBox place = tree();
		RunJournalData journal = RunJournalData.get(level.getServer());
		BlockPos origin = new BlockPos(place.minX(), place.minY(), place.minZ());
		for (BlockPos pos : BlockPos.betweenClosed(place.minX(), place.minY(), place.minZ(), place.maxX(), place.maxY(),
				place.maxZ())) {
			if (after.state(pos.getX() - origin.getX(), pos.getY() - origin.getY(), pos.getZ() - origin.getZ()).isAir()) {
				continue;
			}
			AreaBuild.replace(level, pos, after, origin, () -> journal.record(level, pos, run.id()));
			BlockState state = level.getBlockState(pos);
			if (state.hasBlockEntity()) {
				level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
			}
		}
		AABB area = new AABB(place.minX(), place.minY(), place.minZ(), place.maxX() + 1, place.maxY() + 1, place.maxZ() + 1);
		after.placeEntities(level, origin);
		for (Entity entity : level.getEntities((Entity) null, area, e -> AreaBuild.isIn(place, e) && AreaBuild.isDecoration(e))) {
			entity.addTag(RunMobTag.ENTITY);
			entity.addTag(RunMobTag.of(run.id()));
		}
		sparkle(level, 100);
	}

	// ---- mobs ----

	/** How big a mob type can be; empty if there is no such mob. */
	public static Optional<MazePlaces.MobSize> mobSize(MinecraftServer server, String id) {
		Optional<MinionKind> minion = MinionKind.ofId(id);
		if (minion.isPresent()) {
			return minion.map(MinionKind::size);
		}
		return RunMobs.mobType(server, id).map(type -> {
			Entity example = type.create(server.overworld(), new EntitySpawnRequest(EntitySpawnReason.COMMAND, true));
			int size = example instanceof AbstractCubeMob ? BIGGEST_CUBE : 1;
			if (example != null) {
				example.discard();
			}
			return new MazePlaces.MobSize(type.getWidth() * size, type.getHeight() * size);
		});
	}

	/** Mobs that haven't appeared by the time somebody comes into their piece never do, nor count for the rank. */
	private void noteVisited(MinecraftServer server) {
		for (ServerPlayer player : Participants.living(server, run)) {
			Point at = RunController.positionOf(player);
			if (maze.layout().geometry().grid().contains(at)) {
				maze.layout().cellAt((int) Math.floor(at.x()), (int) Math.floor(at.z())).map(maze.layout()::pieceAt)
						.ifPresent(visited::add);
			}
		}
		int before = waiting.size();
		waiting.removeIf(mob -> visited.contains(maze.layout().pieceAt(mob.cell())));
		if (waiting.size() < before) {
			RunScores.dropMobs(run.id(), before - waiting.size());
		}
	}

	private void letMobsAppear(MinecraftServer server, ServerLevel level) {
		List<Point> living = Participants.living(server, run).stream().map(RunController::positionOf).toList();
		List<ServerPlayer> watching = level.players().stream().filter(player -> !player.isSpectator()).toList();
		List<Point> anybody = watching.stream().map(RunController::positionOf).toList();
		int now = server.getTickCount();
		int appeared = 0;
		int lookedAt = 0;
		for (MazePlaces.Mob mob : List.copyOf(waiting)) {
			if (appeared == MOST_AT_ONCE || lookedAt == MOST_LOOKED_AT) {
				return;
			}
			if (lookAgainAt.getOrDefault(mob, 0) > now || !rules.mayAppear(mob.at(), living, anybody)) {
				continue;
			}
			Optional<MinionKind> minion = MinionKind.ofId(mob.type().id());
			Optional<EntityType<?>> type = minion.isPresent() ? Optional.empty() : RunMobs.mobType(server, mob.type().id());
			if (minion.isEmpty() && type.isEmpty()) {
				continue;
			}
			AABB body = minion.isPresent() ? body(minion.get(), mob.at())
					: type.get().getSpawnAABB(mob.at().x(), mob.at().y(), mob.at().z());
			lookedAt++;
			waiting.remove(mob);
			if (!level.noCollision(body) || watching.stream().anyMatch(player -> canSee(player, body))) {
				waiting.add(mob); // the others come first next time
				lookAgainAt.put(mob, now + LOOK_AGAIN_TICKS);
				continue;
			}
			lookAgainAt.remove(mob);
			appeared++;
			Point at = new Point(mob.at().dimension(), mob.at().x(), mob.at().y(), mob.at().z(),
					level.getRandom().nextFloat() * 360, 0f);
			// None on Peaceful (ops were warned).
			if (minion.isPresent()) {
				KrampusMinions.summon(level, this, minion.get(), false, at, run.id(), scaling, true)
						.ifPresent(spawned -> minions.put(spawned, mob));
				continue;
			}
			RunMobs.spawn(level, type.get(), at, run.id(), scaling.health(), scaling.damage(), RunScores::counted)
					.ifPresent(spawned -> spawned.addTag(RunMobTag.VANISHES));
		}
	}

	private static AABB body(MinionKind kind, Point at) {
		double half = kind.size().width() / 2;
		return new AABB(at.x() - half, at.y(), at.z() - half, at.x() + half, at.y() + kind.size().height(), at.z() + half);
	}

	private void bringBackLost() {
		minions.entrySet().removeIf(entry -> {
			Entity.RemovalReason reason = entry.getKey().getRemovalReason();
			if (reason != null && !reason.shouldDestroy()) {
				waiting.add(entry.getValue());
			}
			return reason != null;
		});
	}

	@Override
	public boolean isGone() {
		return over;
	}

	/** Those it sees, and for a while whom it last saw. */
	@Override
	public List<ServerPlayer> foesOf(KrampusMinion minion, ServerLevel level) {
		List<ServerPlayer> foes = new ArrayList<>();
		for (ServerPlayer player : fighters(level)) {
			if (canFight(player, level) && minion.distanceToSqr(player) <= MINION_SIGHT * MINION_SIGHT
					&& (minion.hasLineOfSight(player) || player == minion.prey && minion.ticksWithoutSight() < MINION_MEMORY)) {
				foes.add(player);
			}
		}
		return foes;
	}

	private List<ServerPlayer> fighters(ServerLevel level) {
		int now = level.getServer().getTickCount();
		if (fightersAt != now) {
			fightersAt = now;
			fighters = Participants.living(level.getServer(), run).stream().filter(player -> canFight(player, level)).toList();
		}
		return fighters;
	}

	/** Also asked again later in the tick: they may have fallen since. */
	private static boolean canFight(ServerPlayer player, ServerLevel level) {
		return player.level() == level && player.isAlive()
				&& (player.gameMode() == GameType.SURVIVAL || player.gameMode() == GameType.ADVENTURE);
	}

	@Override
	public KrampusProps props() {
		return props;
	}

	@Override
	public Collection<KrampusMinion> minions() {
		return minions.keySet();
	}

	@Override
	public Optional<Vec3> home() {
		return Optional.empty();
	}

	@Override
	public LivingEntity blamedFor(KrampusMinion minion) {
		return minion;
	}

	/** Whether any part of it is in their line of sight, wherever they look. */
	private static boolean canSee(ServerPlayer player, AABB body) {
		Vec3 eye = player.getEyePosition();
		if (body.distanceToSqr(eye) > SIGHT * SIGHT) {
			return false;
		}
		AABB inner = body.deflate(0.05);
		Vec3 middle = body.getCenter();
		for (double y : new double[] {inner.minY, middle.y, inner.maxY}) {
			for (double x : new double[] {inner.minX, middle.x, inner.maxX}) {
				for (double z : new double[] {inner.minZ, middle.z, inner.maxZ}) {
					if (player.level().clip(new ClipContext(eye, new Vec3(x, y, z), ClipContext.Block.VISUAL,
							ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** Explosions leave the maze, its door and the tree of an active Run alone. */
	public static boolean isProtected(ServerLevel level, BlockPos pos) {
		if (DungeonsServer.current() == null) {
			return false;
		}
		String dimension = RunController.dimensionOf(level);
		return DungeonsServer.get().mazes().values().stream().anyMatch(maze -> maze.covers(dimension, pos));
	}

	private static void keepLoaded(ServerLevel level, BlockBox box) {
		AreaBuild.chunksOf(box).forEach(at -> level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, at, 1));
	}

	private ServerLevel level(MinecraftServer server) {
		return RunController.level(server, box().dimension());
	}
}
