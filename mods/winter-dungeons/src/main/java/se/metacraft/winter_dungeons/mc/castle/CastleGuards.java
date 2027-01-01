package se.metacraft.winter_dungeons.mc.castle;

import se.metacraft.winter_dungeons.core.boss.MobScaling;
import se.metacraft.winter_dungeons.core.dungeon.ValleyLayout;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawRun;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunMobTag;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.core.run.Story;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.boss.KrampusEffects;
import se.metacraft.winter_dungeons.mc.boss.KrampusProps;
import se.metacraft.winter_dungeons.mc.boss.RiggedMob;
import se.metacraft.winter_dungeons.mc.jigsaw.Jigsaws;
import se.metacraft.winter_dungeons.mc.run.Participants;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.RunJournalData;
import se.metacraft.winter_dungeons.mc.run.RunMobs;
import se.metacraft.winter_dungeons.mc.run.RunScores;
import se.metacraft.winter_dungeons.mc.run.StoryTeller;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;

/**
 * The castle's guards in one Run in the Snowy Valley (user, 2026-12-11): once the ice gate is blown up, two Gingerbread
 * Arbalists appear on the ice spikes and the Frost Golem before the castle. The castle's entrance is closed by dark oak
 * fences ({@link ValleyLayout#CASTLE_FENCES}). When the Golem is dead, {@link ValleyLayout#castlePuzzles} jigsaw
 * puzzles appear at random ones of {@link ValleyLayout#CASTLE_JIGSAWS} (user, 2026-12-11); once all are solved the
 * fences go, row by row from the bottom, with the sound of a gate opening. Every block change goes through the Run
 * journal, so the fences are back for the next Run. Santa tells the story on coming into the basin and at the Golem's
 * death; the action bar counts the solved puzzles.
 */
public final class CastleGuards {
	private static final Map<UUID, CastleGuards> ACTIVE = new HashMap<>();
	/** Ticks between the fence rows going. */
	private static final int ROW_TICKS = 4;
	/** Beyond this z (north of the ice wall) somebody has come into the castle's basin. */
	private static final double BASIN_Z = -78;

	/** One guard; another takes its place if its chunk was unloaded after all. */
	private static final class Post {
		private final Point home;
		private final BiFunction<ServerLevel, CastleGuards, RiggedMob> make;
		private RiggedMob mob;

		private Post(Point home, BiFunction<ServerLevel, CastleGuards, RiggedMob> make) {
			this.home = home;
			this.make = make;
		}
	}

	private final Run run;
	private final MobScaling scaling;
	private final List<Post> posts = new ArrayList<>();
	private final KrampusProps props = new KrampusProps();
	private Post golem;
	private boolean spawned;
	private boolean gone;
	private boolean entered;
	/** Since the Golem died; {@code null} before, or if there couldn't be any. */
	private Jigsaws puzzles;
	private boolean golemDead;
	/** -1 until the Golem is dead; then the ticks since. */
	private int opening = -1;

	private CastleGuards(Run run) {
		this.run = run;
		this.scaling = MobScaling.of(DungeonsServer.get().config(), run.difficulty(), run.participants().size());
	}

	/** At server start: the first guards would otherwise stop the server when they appear, in the middle of a Run. */
	public static void warmUp(MinecraftServer server) {
		new CastleGingerbread(server.overworld(), null, 0).warmUp();
		new CastleGolem(server.overworld(), null).warmUp();
		new CastleGolem(server.overworld(), null).warmUpSearches(server.overworld());
	}

	/** At Run start: only Runs in the Snowy Valley have the castle. */
	public static void start(Run run) {
		if (run.start() != null && ValleyLayout.DIMENSION.equals(run.start().dimension())) {
			ACTIVE.put(run.id(), new CastleGuards(run));
			// The two arbalists and the golem count for the rank from the start.
			RunScores.expectMobs(run.id(), 3);
		}
	}

	/** Whether the Run has the castle (and its puzzles). */
	public static boolean has(UUID runId) {
		return ACTIVE.containsKey(runId);
	}

	/** The guards are Run mobs, which go by themselves; what they shot goes here. */
	public static void runEnded(Run run) {
		CastleGuards guards = ACTIVE.remove(run.id());
		if (guards != null) {
			guards.gone = true;
			guards.props.clear();
		}
	}

	static boolean isGuard(Entity entity) {
		return entity instanceof CastleGingerbread || entity instanceof CastleGolem;
	}

	/** Call once per server tick. */
	public static void tick(MinecraftServer server) {
		for (CastleGuards guards : List.copyOf(ACTIVE.values())) {
			RunRooms rooms = DungeonsServer.get().runRooms().get(guards.run.id());
			ServerLevel level = RunController.level(server, ValleyLayout.DIMENSION);
			if (rooms != null && level != null) {
				guards.tick(server, level, rooms);
			}
		}
	}

	private void tick(MinecraftServer server, ServerLevel level, RunRooms rooms) {
		if (!spawned) {
			// When the ice gate is blown up (or straight away without a Rails Room).
			if (!rooms.has(Room.RAILS) || rooms.isCleared(Room.RAILS)) {
				spawn(server, level);
			}
			return;
		}
		keepGuards(level);
		Map<UUID, Point> living = new LinkedHashMap<>();
		Participants.living(server, run).forEach(p -> living.put(p.getUUID(), RunController.positionOf(p)));
		if (!entered && living.values().stream()
				.anyMatch(at -> ValleyLayout.DIMENSION.equals(at.dimension()) && at.z() < BASIN_Z)) {
			entered = true;
			StoryTeller.chapter(server, run, Story.Chapter.CASTLE);
		}
		if (!golemDead && (golem == null || golem.mob.isDeadOrDying() || golem.mob.isRemoved())) {
			golemDead = true;
			startPuzzles(server);
		}
		if (puzzles != null) {
			puzzles.tick(server, living, false);
		}
		if (opening >= 0) {
			openFences(level);
		}
		props.tick(level, foes(level));
	}

	// ---- the guards ----

	private void spawn(MinecraftServer server, ServerLevel level) {
		spawned = true;
		closeFences(level);
		posts.add(new Post(ValleyLayout.GINGERBREAD_WEST, (l, g) -> new CastleGingerbread(l, g, 20)));
		posts.add(new Post(ValleyLayout.GINGERBREAD_EAST, (l, g) -> new CastleGingerbread(l, g, 42)));
		golem = new Post(ValleyLayout.FROST_GOLEM, CastleGolem::new);
		posts.add(golem);
		for (Post post : posts) {
			spawn(level, post);
		}
		if (golem.mob == null) {
			golem = null; // e.g. on Peaceful: the gate opens all the same
		}
		DungeonsMod.LOGGER.info("Run {} of {}: castle guards spawned", run.id(), run.dungeonName());
	}

	// ---- the puzzles ----

	/** The Golem is dead: the puzzles appear; without any (no pictures) the gate opens straight away. */
	private void startPuzzles(MinecraftServer server) {
		StoryTeller.chapter(server, run, Story.Chapter.GOLEM_FALLEN);
		puzzles = Jigsaws.startPuzzles(server, run, ValleyLayout.CASTLE_JIGSAWS,
				ValleyLayout.castlePuzzles(run.participants().size()), s -> {
			StoryTeller.santa(s, run, "All the puzzles are solved - the seal is broken and the castle gate is opening!");
			opening = 0;
		}).orElse(null);
		if (puzzles == null) {
			opening = 0;
		} else {
			Sounds.play(Participants.online(server, run), SoundMoment.TRIGGER_FIRED);
		}
	}

	/** {@code Puzzles 1/3} while the castle's puzzles are being solved. */
	public static Optional<String> objective(UUID runId) {
		CastleGuards guards = ACTIVE.get(runId);
		if (guards == null || guards.puzzles == null || guards.puzzles.rules().isFinished()) {
			return Optional.empty();
		}
		JigsawRun rules = guards.puzzles.rules();
		return Optional.of("Puzzles " + rules.solvedSmall() + "/" + rules.smallCount());
	}

	private boolean spawn(ServerLevel level, Post post) {
		keepLoaded(level, post.home);
		RiggedMob mob = RunScores.counted(post.make.apply(level, this));
		mob.addTag(RunMobTag.ENTITY);
		// Their health is as the user asked, on every difficulty; their damage follows it.
		if (RunMobs.spawn(level, mob, post.home, run.id(), 1, scaling.damage()).isEmpty()) {
			return false;
		}
		mob.appear(level);
		level.sendParticles(ParticleTypes.SNOWFLAKE, post.home.x(), post.home.y() + 1, post.home.z(), 40, 0.5, 1, 0.5, 0.05);
		post.mob = mob;
		return true;
	}

	/** They aren't saved, so their chunks stay loaded; one unloaded all the same comes back. */
	private void keepGuards(ServerLevel level) {
		for (Post post : List.copyOf(posts)) {
			RiggedMob old = post.mob;
			if (old == null) {
				posts.remove(post);
				continue;
			}
			boolean unloaded = old.isRemoved() && !old.getRemovalReason().shouldDestroy() && !old.isDeadOrDying();
			if (!unloaded && (old.isRemoved() || old.isDeadOrDying())) {
				posts.remove(post);
			} else if (unloaded && spawn(level, post)) {
				post.mob.setHealth(old.getHealth());
			} else if (level.getServer().getTickCount() % 20 == 0) {
				keepLoaded(level, post.home);
			}
		}
	}

	private static void keepLoaded(ServerLevel level, Point home) {
		level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL,
				ChunkPos.containing(BlockPos.containing(home.x(), home.y(), home.z())), 2);
	}

	/** Living Participants they can fight. */
	List<ServerPlayer> foes(ServerLevel level) {
		return Participants.living(level.getServer(), run).stream()
				.filter(p -> p.level() == level && p.isAlive())
				.filter(p -> p.gameMode() == GameType.SURVIVAL || p.gameMode() == GameType.ADVENTURE).toList();
	}

	KrampusProps props() {
		return props;
	}

	boolean isGone() {
		return gone;
	}

	// ---- the fences ----

	private static final BlockState FENCE = Blocks.DARK_OAK_FENCE.defaultBlockState()
			.setValue(FenceBlock.EAST, true).setValue(FenceBlock.WEST, true);

	/** Puts the fences where there is nothing (a world unpacked from the map before they were added). */
	private void closeFences(ServerLevel level) {
		BlockBox box = ValleyLayout.CASTLE_FENCES;
		RunJournalData journal = RunJournalData.get(level.getServer());
		for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			if (level.getBlockState(pos).isAir()) {
				journal.set(level, pos.immutable(), FENCE, run.id());
			}
		}
	}

	/** One row every {@link #ROW_TICKS}, from the bottom up, like a gate being raised. */
	private void openFences(ServerLevel level) {
		BlockBox box = ValleyLayout.CASTLE_FENCES;
		int rows = box.maxY() - box.minY() + 1;
		if (opening > rows * ROW_TICKS) {
			return;
		}
		Vec3 middle = new Vec3((box.minX() + box.maxX() + 1) / 2.0, box.minY() + rows / 2.0, (box.minZ() + box.maxZ() + 1) / 2.0);
		if (opening == 0) {
			KrampusEffects.sound(level, middle, "minecraft:block.iron_door.open", 3f, 0.5f);
			KrampusEffects.sound(level, middle, "minecraft:block.piston.contract", 3f, 0.5f);
			KrampusEffects.sound(level, middle, "minecraft:block.chain.break", 3f, 0.6f);
		}
		if (opening % ROW_TICKS == 0) {
			int y = box.minY() + opening / ROW_TICKS;
			RunJournalData journal = RunJournalData.get(level.getServer());
			for (int x = box.minX(); x <= box.maxX(); x++) {
				for (int z = box.minZ(); z <= box.maxZ(); z++) {
					BlockPos pos = new BlockPos(x, y, z);
					BlockState state = level.getBlockState(pos);
					// Only the fences: whatever else is there is part of the castle.
					if (state.is(Blocks.DARK_OAK_FENCE) && journal.set(level, pos, Blocks.AIR.defaultBlockState(), run.id())) {
						level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), x + 0.5, y + 0.5, z + 0.5,
								8, 0.3, 0.3, 0.3, 0.05);
					}
				}
			}
			KrampusEffects.sound(level, middle, "minecraft:block.wooden_door.open", 2f, 0.5f);
		}
		if (opening == rows * ROW_TICKS) {
			KrampusEffects.sound(level, middle, "minecraft:block.iron_door.close", 3f, 0.4f);
			DungeonsMod.LOGGER.info("Run {} of {}: the castle gate is open", run.id(), run.dungeonName());
		}
		opening++;
	}
}
