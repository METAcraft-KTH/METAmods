package se.metacraft.winter_dungeons.mc.run;

import se.metacraft.winter_dungeons.core.boss.BossScaling;
import se.metacraft.winter_dungeons.core.boss.KrampusStats;
import se.metacraft.winter_dungeons.core.boss.MobScaling;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.SpawnPoint;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.run.FiredTrigger;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunEnd;
import se.metacraft.winter_dungeons.core.run.RunMobTag;
import se.metacraft.winter_dungeons.core.run.RunTriggers;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.boss.ArenaEntrance;
import se.metacraft.winter_dungeons.mc.boss.KrampusBoss;
import se.metacraft.winter_dungeons.mc.loot.LootCeremony;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.util.List;
import java.util.Optional;

/**
 * Fires each Run's Triggers (rules in {@link RunTriggers}) and spawns their mobs through {@link RunMobs}
 * (SPEC.md section 7). Tick order: after {@code RunController.tick}, so an ended Run fires nothing.
 */
public final class TriggerFiring {
	private TriggerFiring() {
	}

	/** At Run start: warns ops on Peaceful, copies the Dungeon's Triggers, fixes the scaling and fires {@code start}. */
	static void start(MinecraftServer server, Run run, Dungeon dungeon) {
		DungeonsServer state = DungeonsServer.get();
		ServerLevel startLevel = RunController.level(server, run.start().dimension());
		if (startLevel != null && startLevel.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {
			RunController.warnOps(server, "Warning: server difficulty is Peaceful – hostile mobs will not spawn.");
		}
		RunSpawns spawns = new RunSpawns(RunTriggers.of(dungeon, state.runRooms().get(run.id()).variantMarkers()),
				MobScaling.of(state.config(), run.difficulty(), run.participants().size()),
				BossScaling.of(state.config(), run.difficulty(), run.participants().size()));
		state.runSpawns().put(run.id(), spawns);
		fire(server, run, spawns, spawns.triggers().start());
	}

	/** Fires box Triggers entered by a living, online Participant. Call once per server tick. */
	public static void tick(MinecraftServer server) {
		DungeonsServer state = DungeonsServer.get();
		for (Run run : state.runs().all()) {
			if (state.runs().isLooting(run.id())) {
				continue;
			}
			RunSpawns spawns = state.runSpawns().get(run.id());
			if (spawns == null) {
				continue;
			}
			List<Point> living = Participants.living(server, run).stream()
					.filter(player -> !ArenaEntrance.isWatching(player)) // the camera flies about the arena
					.map(RunController::positionOf).toList();
			if (!living.isEmpty()) {
				// Krampus comes with the arena's cut scene, once everybody is there, not when one walks near.
				fire(server, run, spawns, spawns.triggers().enter(living, ArenaEntrance.holdsBoss(run)));
			}
		}
	}

	/** Fires the Run's unfired box Triggers that contain one of these living Participant positions. */
	public static void enter(MinecraftServer server, Run run, List<Point> living) {
		RunSpawns spawns = DungeonsServer.get().runSpawns().get(run.id());
		if (spawns != null) {
			fire(server, run, spawns, spawns.triggers().enter(living));
		}
	}

	/** At Run end (any cause): forget its Triggers and release its mobs. */
	static void runEnded(MinecraftServer server, Run run) {
		DungeonsServer.get().runSpawns().remove(run.id());
		DungeonsServer.get().bosses().remove(run.id());
		int released = RunMobs.release(server, run.id());
		DungeonsMod.LOGGER.info("Run {}: {} loaded Run mob(s) lost persistence", run.id(), released);
	}

	private static void fire(MinecraftServer server, Run run, RunSpawns spawns, List<FiredTrigger> fired) {
		MobScaling scaling = spawns.scaling();
		for (FiredTrigger trigger : fired) {
			int spawned = 0;
			int wanted = 0;
			for (SpawnPoint point : trigger.spawnPoints()) {
				wanted += scaling.count(point.baseCount());
				spawned += spawn(server, run, point, scaling);
			}
			DungeonsMod.LOGGER.info("Run {} of {}: Trigger {} fired, {} of {} mob(s) spawned",
					run.id(), run.dungeonName(), trigger.name(), spawned, wanted);
			Sounds.play(Participants.online(server, run).stream()
					.filter(p -> trigger.heardAt(RunController.positionOf(p)))
					.toList(), SoundMoment.TRIGGER_FIRED);
			trigger.boss().ifPresent(at -> spawnBoss(server, run, at, spawns));
		}
	}

	/** The Boss: Krampus, a Run mob with Boss scaling and the Boss tag (SPEC.md section 15). */
	private static void spawnBoss(MinecraftServer server, Run run, Point at, RunSpawns spawns) {
		ServerLevel level = RunController.level(server, at.dimension());
		BossScaling scaling = spawns.boss();
		Optional<KrampusBoss> boss = level == null ? Optional.empty()
				: Optional.of(new KrampusBoss(level, run.id(), scaling, spawns.scaling()))
						.filter(krampus -> RunMobs.spawn(level, krampus, at, run.id(),
								KrampusStats.healthMultiplier(scaling), scaling.damage()).isPresent());
		boss.ifPresentOrElse(mob -> {
			mob.addTag(RunMobTag.BOSS);
			mob.appear(level);
			DungeonsServer.get().bosses().put(run.id(), mob);
			Sounds.play(Participants.online(server, run), SoundMoment.BOSS_SPAWN);
			DungeonsMod.LOGGER.info("Run {} of {}: Boss spawned with {} HP", run.id(), run.dungeonName(),
					mob.getMaxHealth());
		}, () -> DungeonsMod.LOGGER.error("Run {} of {}: the Boss could not spawn in {} (Peaceful?)", run.id(),
				run.dungeonName(), at.dimension()));
	}

	/**
	 * A mob died: if it was the current Run's Boss, that Run is won. It ends now, or after the loot ceremony where there
	 * is one.
	 */
	public static void onDeath(LivingEntity entity) {
		if (!(entity instanceof Mob mob) || !(entity.level() instanceof ServerLevel level)) {
			return;
		}
		DungeonsServer state = DungeonsServer.current();
		if (state == null) {
			return;
		}
		MinecraftServer server = level.getServer();
		if (state.runs().runOfBoss(mob.entityTags()).filter(run -> LootCeremony.start(server, run)).isPresent()) {
			return;
		}
		Optional<RunEnd> end = state.runs().bossDied(mob.entityTags(), server.getTickCount());
		end.ifPresent(e -> RunController.finish(server, e));
	}

	private static int spawn(MinecraftServer server, Run run, SpawnPoint point, MobScaling scaling) {
		ServerLevel level = RunController.level(server, point.position().dimension());
		Optional<EntityType<?>> type = RunMobs.mobType(server, point.type());
		if (level == null || type.isEmpty()) {
			DungeonsMod.LOGGER.error("{} spawn point #{}: can't spawn {} in {}", run.dungeonName(), point.number(),
					point.type(), point.position().dimension());
			return 0;
		}
		return RunMobs.spawn(level, type.get(), point.position(), run.id(), scaling.count(point.baseCount()),
				scaling.health(), scaling.damage());
	}
}
