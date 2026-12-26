package se.metacraft.winter_dungeons.mc.boss;

import se.metacraft.winter_dungeons.core.boss.ArenaCutScene;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.maze.MazeGeometry;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.loot.LootCeremony;
import se.metacraft.winter_dungeons.mc.run.Participants;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.RunEntities;
import se.metacraft.winter_dungeons.mc.run.StoryTeller;
import se.metacraft.winter_dungeons.mc.run.TriggerFiring;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The way into the Boss arena in one Run (SPEC.md section 18; user, 2026-12-11): the porch's corridor is closed towards
 * the ring. Once every living, online Participant is in it, all of them watch Krampus appear through one camera
 * ({@link ArenaCutScene}), as spectators, and are then put down in the ring, in Adventure mode again. Whoever comes later
 * (was offline, or came back) is put there straight away.
 */
public final class ArenaEntrance {
	private static final Map<UUID, ArenaEntrance> ACTIVE = new HashMap<>();
	/** Ticks between the camera being sent and being looked through, so the client knows it. */
	private static final int CAMERA_DELAY = 2;
	/** How far apart the party is put down, side by side. */
	private static final double LANDING_GAP = 1.5;

	private final Run run;
	private final MazeGeometry.ArenaPlace place;
	private final ArenaCutScene scene;
	/** -1 while the party gathers; then the scene's tick. */
	private int tick = -1;
	private boolean done;
	private Display.BlockDisplay camera;
	private final Set<UUID> watching = new HashSet<>();

	private ArenaEntrance(Run run, MazeGeometry.ArenaPlace place) {
		this.run = run;
		this.place = place;
		BlockLocation middle = place.middle();
		this.scene = new ArenaCutScene(middle.x() + 0.5, middle.y(), middle.z() + 0.5, place.porchSide());
	}

	/** At Run start, once the Run's maze is known. */
	public static void start(Run run, RunRooms rooms) {
		rooms.maze().flatMap(maze -> maze.plan().settings().arenaPlace())
				.ifPresent(place -> ACTIVE.put(run.id(), new ArenaEntrance(run, place)));
	}

	/** After the Participants went out: nobody looks through the camera any more. */
	public static void runEnded(MinecraftServer server, Run run) {
		ArenaEntrance entrance = ACTIVE.remove(run.id());
		if (entrance != null) {
			entrance.watching.forEach(id -> Participants.player(server, id).ifPresent(p -> p.setCamera(p)));
			if (entrance.camera != null) {
				entrance.camera.discard();
			}
		}
	}

	/** Whether the Run's party hasn't been brought into the arena yet: until then only the cut scene brings the Boss. */
	public static boolean holdsBoss(Run run) {
		ArenaEntrance entrance = ACTIVE.get(run.id());
		return entrance != null && entrance.tick < 0;
	}

	/** Whether the player is watching the cut scene: they don't fire Triggers meanwhile. */
	public static boolean isWatching(ServerPlayer player) {
		return ACTIVE.values().stream().anyMatch(e -> e.tick >= 0 && !e.done && e.watching.contains(player.getUUID()));
	}

	/** Call once per server tick. */
	public static void tick(MinecraftServer server) {
		for (ArenaEntrance entrance : List.copyOf(ACTIVE.values())) {
			ServerLevel level = RunController.level(server, entrance.place.box().dimension());
			if (level != null && !LootCeremony.isOn(entrance.run.id())) {
				entrance.tick(server, level);
			}
		}
	}

	private void tick(MinecraftServer server, ServerLevel level) {
		List<ServerPlayer> living = Participants.living(server, run);
		if (done) {
			// Late-comers, and anybody who left during the scene and came back.
			for (ServerPlayer player : living) {
				boolean waiting = place.waiting().contains(RunController.positionOf(player));
				if (waiting || watching.contains(player.getUUID()) && player.isSpectator()) {
					land(server, player, 0);
				}
			}
			return;
		}
		if (tick < 0) {
			List<Point> where = living.stream().map(RunController::positionOf).toList();
			if (ArenaCutScene.allGathered(where, place.waiting())) {
				begin(level, living);
			}
			return;
		}
		tick++;
		ArenaCutScene.Pose pose = scene.at(tick);
		camera.setPos(pose.x(), pose.y(), pose.z());
		camera.setYRot(pose.yaw());
		camera.setXRot(pose.pitch());
		for (ServerPlayer player : living) {
			if (!watching.contains(player.getUUID())) {
				continue;
			}
			if (!player.isSpectator()) {
				player.setGameMode(GameType.SPECTATOR);
			}
			if (tick >= CAMERA_DELAY && player.getCamera() != camera) {
				player.setCamera(camera); // also after sneaking out of it
			}
		}
		if (tick == ArenaCutScene.BOSS_AT) {
			bossAppears(server, level);
		}
		if (tick == ArenaCutScene.TITLE_AT) {
			// Only the story in chat, no title (user, 2026-12-11).
			StoryTeller.arena(server, run, se.metacraft.winter_dungeons.core.run.Story.Chapter.ARENA_BOSS);
		}
		if (tick >= ArenaCutScene.TICKS) {
			finish(server);
		}
	}

	private void begin(ServerLevel level, List<ServerPlayer> party) {
		tick = 0;
		camera = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level);
		((se.metacraft.winter_dungeons.mc.mixin.DisplayAccessor) camera).dungeons$setPosRotInterpolationDuration(2);
		ArenaCutScene.Pose pose = scene.at(0);
		camera.snapTo(pose.x(), pose.y(), pose.z(), pose.yaw(), pose.pitch());
		level.addFreshEntity(camera);
		RunEntities.add(level, camera, run.id());
		for (ServerPlayer player : party) {
			watching.add(player.getUUID());
			player.setGameMode(GameType.SPECTATOR);
		}
		level.playSound(null, pose.x(), pose.y(), pose.z(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.HOSTILE, 2f, 0.6f);
		DungeonsMod.LOGGER.info("Run {} of {}: the party is at the arena - cut scene", run.id(), run.dungeonName());
		StoryTeller.arena(level.getServer(), run, se.metacraft.winter_dungeons.core.run.Story.Chapter.ARENA_ARRIVAL);
	}

	private void bossAppears(MinecraftServer server, ServerLevel level) {
		BlockLocation middle = place.middle();
		double x = middle.x() + 0.5;
		double y = middle.y();
		double z = middle.z() + 0.5;
		LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
		if (bolt != null) {
			bolt.snapTo(x, y, z);
			bolt.setVisualOnly(true);
			level.addFreshEntity(bolt);
		}
		level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 1, z, 120, 1.5, 1.5, 1.5, 0.05);
		level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y + 0.5, z, 80, 2.5, 0.3, 2.5, 0.02);
		level.playSound(null, x, y, z, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.5f, 0.8f);
		TriggerFiring.enter(server, run, List.of(new Point(middle.dimension(), x, y, z, 0f, 0f)));
	}

	private void finish(MinecraftServer server) {
		done = true;
		List<ServerPlayer> party = watchers(server);
		for (int i = 0; i < party.size(); i++) {
			land(server, party.get(i), (i - (party.size() - 1) / 2.0) * LANDING_GAP);
		}
		camera.discard();
		DungeonsMod.LOGGER.info("Run {} of {}: the party is in the arena", run.id(), run.dungeonName());
	}

	/** Into the ring, in Adventure mode, looking at the Boss; {@code aside} along the line they stand in. */
	private void land(MinecraftServer server, ServerPlayer player, double aside) {
		player.setCamera(player);
		Point landing = place.landing();
		double rad = Math.toRadians(landing.yaw());
		Point at = new Point(landing.dimension(), landing.x() + Math.cos(rad) * aside, landing.y(),
				landing.z() + Math.sin(rad) * aside, landing.yaw(), landing.pitch());
		RunController.teleport(server, player, at);
		player.setGameMode(GameType.ADVENTURE);
		player.resetFallDistance();
	}

	private List<ServerPlayer> watchers(MinecraftServer server) {
		List<ServerPlayer> players = new ArrayList<>();
		for (UUID id : watching) {
			Optional<ServerPlayer> player = Participants.player(server, id);
			player.filter(p -> Participants.status(server, run, id).living()).ifPresent(players::add);
		}
		return players;
	}
}
