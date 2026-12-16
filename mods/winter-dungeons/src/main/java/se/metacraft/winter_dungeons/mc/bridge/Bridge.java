package se.metacraft.winter_dungeons.mc.bridge;

import se.metacraft.winter_dungeons.core.boss.MobScaling;
import se.metacraft.winter_dungeons.core.bridge.BridgeConfig;
import se.metacraft.winter_dungeons.core.bridge.BridgeRun;
import se.metacraft.winter_dungeons.core.bridge.BridgeSettings;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Walk;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunMobTag;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.boss.KrampusProps;
import se.metacraft.winter_dungeons.mc.jigsaw.Jigsaws;
import se.metacraft.winter_dungeons.mc.room.RoomController;
import se.metacraft.winter_dungeons.mc.run.Participants;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.RunMobs;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Room 2 in one Run (SPEC.md section 16; rules in {@link BridgeRun}). */
public final class Bridge {
	/** One snowman; another entity takes its place if its chunk was unloaded after all. */
	private static final class Post {
		private final Point home;
		private final int firstBarrage;
		private BridgeSnowman snowman;

		private Post(Point home, int firstBarrage) {
			this.home = home;
			this.firstBarrage = firstBarrage;
		}
	}

	private final Run run;
	private final BridgeSettings setup;
	private final BridgeConfig config;
	private final BridgeRun rules;
	private final MobScaling scaling;
	/** The party's factor of the snowmen's health and throwing pace. */
	private final double factor;
	/** The posts whose snowman still lives. */
	private final List<Post> posts = new ArrayList<>();
	private final KrampusProps props = new KrampusProps();
	/** {@code null} until phase 2. */
	private Jigsaws jigsaws;

	private Bridge(Run run, BridgeSettings setup) {
		this.run = run;
		this.setup = setup;
		this.config = DungeonsServer.get().config().rooms().bridge();
		this.rules = new BridgeRun(setup, config);
		int players = run.participants().size();
		this.scaling = MobScaling.of(DungeonsServer.get().config(), run.difficulty(), players);
		this.factor = DungeonsServer.get().config().rooms().party(players).snowmanHealth();
	}

	/** At Run start. */
	public static void start(Run run, RunRooms rooms) {
		rooms.bridge().ifPresent(setup -> DungeonsServer.get().bridges().put(run.id(), new Bridge(run, setup)));
	}

	/** The snowmen and jigsaws are Run entities, which go by themselves. */
	public static void runEnded(Run run) {
		Bridge bridge = DungeonsServer.get().bridges().remove(run.id());
		if (bridge != null) {
			bridge.props.clear();
		}
	}

	/** Call once per server tick. */
	public static void tick(MinecraftServer server) {
		for (Bridge bridge : List.copyOf(DungeonsServer.get().bridges().values())) {
			RunRooms rooms = DungeonsServer.get().runRooms().get(bridge.run.id());
			if (rooms != null) {
				bridge.tick(server, rooms);
			}
		}
	}

	private void tick(MinecraftServer server, RunRooms rooms) {
		Map<UUID, ServerPlayer> living = new LinkedHashMap<>();
		Map<UUID, BridgeRun.Standing> spots = new LinkedHashMap<>();
		for (ServerPlayer player : Participants.living(server, run)) {
			living.put(player.getUUID(), player);
			spots.put(player.getUUID(), new BridgeRun.Standing(RunController.positionOf(player), player.onGround()));
		}
		keepSnowmen(server);
		BridgeRun.Step step = rules.tick(spots, rooms.isCleared(Room.BRIDGE));
		step.sentBack().forEach(id -> RoomController.sendBack(living.get(id), Room.BRIDGE));
		if (step.spawnSnowmen()) {
			spawnSnowmen(server);
		}
		if (step.removeSnowmen()) {
			removeSnowmen();
		}
		if (step.phaseTwo()) {
			startPhaseTwo(server);
		}
		if (jigsaws != null) {
			Map<UUID, Point> positions = new LinkedHashMap<>();
			spots.forEach((id, spot) -> positions.put(id, spot.at()));
			jigsaws.tick(server, positions, rooms.isCleared(Room.BRIDGE));
		}
		rooms.setObjective(Room.BRIDGE, jigsaws == null ? rules.objective() : jigsaws.rules().objective());
		ServerLevel level = level(server);
		if (level != null) {
			props.tick(level, foes(level));
		}
	}

	private ServerLevel level(MinecraftServer server) {
		return RunController.level(server, setup.far().dimension());
	}

	// ---- snowmen ----

	private void spawnSnowmen(MinecraftServer server) {
		int barrageTicks = config.barrageTicks(factor);
		for (Point home : setup.snowmenInOrder()) {
			Post post = new Post(home, posts.size() * barrageTicks / BridgeSettings.SNOWMEN);
			if (spawn(server, post)) {
				posts.add(post);
			}
		}
		DungeonsMod.LOGGER.info("Run {} of {}: {} of {} Bridge snowmen spawned", run.id(), run.dungeonName(), posts.size(),
				BridgeSettings.SNOWMEN);
	}

	private boolean spawn(MinecraftServer server, Post post) {
		ServerLevel level = RunController.level(server, post.home.dimension());
		if (level == null) {
			return false;
		}
		keepLoaded(level, post.home);
		level.getChunk(BlockPos.containing(post.home.x(), post.home.y(), post.home.z()));
		BridgeSnowman snowman = new BridgeSnowman(level, this, config.barrageTicks(factor), post.firstBarrage);
		snowman.addTag(RunMobTag.ENTITY);
		if (RunMobs.spawn(level, snowman, post.home, run.id(), scaling.health() * factor, scaling.damage()).isEmpty()) {
			return false;
		}
		snowman.appear(level);
		post.snowman = snowman;
		return true;
	}

	/** Counts those that live. They aren't saved, so their chunks stay loaded; one unloaded all the same comes back. */
	private void keepSnowmen(MinecraftServer server) {
		for (Post post : List.copyOf(posts)) {
			BridgeSnowman old = post.snowman;
			boolean unloaded = old.isRemoved() && !old.getRemovalReason().shouldDestroy() && !old.isDeadOrDying();
			if (!unloaded && (old.isRemoved() || old.isDeadOrDying())) {
				posts.remove(post);
			} else if (unloaded && spawn(server, post)) {
				post.snowman.setHealth(old.getHealth());
			} else if (server.getTickCount() % 20 == 0) {
				keepLoaded(RunController.level(server, post.home.dimension()), post.home);
			}
		}
		rules.setSnowmenLeft(posts.size());
	}

	private static void keepLoaded(ServerLevel level, Point home) {
		level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL,
				ChunkPos.containing(BlockPos.containing(home.x(), home.y(), home.z())), 2);
	}

	private void removeSnowmen() {
		for (Post post : posts) {
			if (post.snowman.level() instanceof ServerLevel level) {
				level.sendParticles(ParticleTypes.POOF, post.snowman.getX(), post.snowman.getY() + 1, post.snowman.getZ(), 15,
						0.4, 0.6, 0.4, 0.05);
			}
			post.snowman.discard();
		}
		posts.clear();
		props.clear();
	}

	/** Living Participants they can fight. */
	List<ServerPlayer> foes(ServerLevel level) {
		return Participants.living(level.getServer(), run).stream()
				.filter(p -> p.level() == level && p.isAlive())
				.filter(p -> p.gameMode() == GameType.SURVIVAL || p.gameMode() == GameType.ADVENTURE).toList();
	}

	BridgeConfig config() {
		return config;
	}

	Run run() {
		return run;
	}

	Walk walk(ServerPlayer player) {
		return rules.walk(player.getUUID());
	}

	boolean projectilesHurt() {
		return rules.projectilesHurt();
	}

	KrampusProps props() {
		return props;
	}

	// ---- phase 2 ----

	/** All snowmen are dead. Happens once per Run, never in a Room an admin has cleared. */
	private void startPhaseTwo(MinecraftServer server) {
		DungeonsMod.LOGGER.info("Run {} of {}: Bridge phase 2 starts", run.id(), run.dungeonName());
		Sounds.play(Participants.online(server, run), SoundMoment.TRIGGER_FIRED);
		jigsaws = Jigsaws.start(server, run, setup);
	}

	// ---- falling off ----

	/** Whether they have fallen off and are about to be sent back. */
	public static boolean isFallingOff(ServerPlayer player) {
		return of(player).filter(bridge -> bridge.rules.isFallingOff(player.getUUID(), RunController.positionOf(player)))
				.isPresent();
	}

	private static Optional<Bridge> of(ServerPlayer player) {
		DungeonsServer state = DungeonsServer.get();
		return state.runs().runOf(player.getUUID()).map(run -> state.bridges().get(run.id()));
	}
}
