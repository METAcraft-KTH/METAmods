package se.metacraft.winter_dungeons.mc.run;

import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.run.EndCause;
import se.metacraft.winter_dungeons.core.run.ParticipantState;
import se.metacraft.winter_dungeons.core.run.PlayerMode;
import se.metacraft.winter_dungeons.core.run.Reconnect;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunEnd;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.core.run.Runs;
import se.metacraft.winter_dungeons.core.score.RunScore;
import se.metacraft.winter_dungeons.core.sound.RunTimerSounds;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.boss.KrampusBoss;
import se.metacraft.winter_dungeons.mc.castle.CastleGuards;
import se.metacraft.winter_dungeons.mc.loot.LootCeremony;
import se.metacraft.winter_dungeons.mc.presents.Presents;
import se.metacraft.winter_dungeons.mc.queue.CooldownsData;
import se.metacraft.winter_dungeons.mc.queue.Entrances;
import se.metacraft.winter_dungeons.mc.room.RoomController;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import se.metacraft.winter_dungeons.mc.util.Chat;
import se.metacraft.winter_dungeons.mc.util.Codecs;
import se.metacraft.winter_dungeons.mc.util.Look;
import se.metacraft.winter_dungeons.mc.util.Messages;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

/**
 * Applies the Run lifecycle (rules in {@link Runs}) to the game: teleporting, game modes, titles, timers,
 * per-player Run data and the world record of active Runs (SPEC.md section 4).
 */
public final class RunController {
	/** Per-player Run state (SPEC.md section 10). Persistent, never synced to clients. */
	public static final AttachmentType<ParticipantState> PARTICIPANT = AttachmentRegistry.create(
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "participant"),
			builder -> builder.persistent(Codecs.PARTICIPANT).copyOnDeath());

	/** How often action bars (Run timer, Queue Zone texts) are re-sent. */
	public static final int ACTION_BAR_REFRESH_TICKS = 10;
	static final String ADMIN_CANCELLED = "An admin cancelled your Dungeon Run.";
	static final String RESTART_CANCELLED = "The server restarted – your Dungeon Run was cancelled.";

	private RunController() {
	}

	/** Forces the attachment type to register during mod initialisation. */
	public static void init() {
	}

	public static PlayerMode modeOf(ServerPlayer player) {
		return PlayerMode.valueOf(player.gameMode().name());
	}

	/**
	 * Starts a Run: saves each Participant's game mode and the Exit Point on the player, teleports them to
	 * the Start Point in Adventure mode, shows the title and locks the Dungeon.
	 */
	public static void start(MinecraftServer server, Dungeon dungeon, Difficulty difficulty, List<ServerPlayer> participants) {
		DungeonsServer state = DungeonsServer.get();
		ServerLevel startLevel = level(server, dungeon.start().dimension());
		if (startLevel == null) {
			DungeonsMod.LOGGER.error("Can't start a Run of {}: Start Point dimension {} doesn't exist",
					dungeon.name(), dungeon.start().dimension());
			return;
		}
		Run run = state.runs().start(dungeon, difficulty,
				participants.stream().map(ServerPlayer::getUUID).toList(),
				state.config(), server.getTickCount(), System.currentTimeMillis());
		Look look = Look.of(dungeon);
		for (ServerPlayer player : participants) {
			player.setAttached(PARTICIPANT, new ParticipantState(run.id(), modeOf(player), run.exit(), false));
			teleport(server, player, run.start());
			player.setGameMode(GameType.ADVENTURE);
			Messages.runStartTitle(player, look, run.difficulty(), run.timeLimitTicks());
			Sounds.play(player, SoundMoment.RUN_TELEPORT);
			Sounds.play(player, SoundMoment.RUN_HORN);
		}
		saveActiveRuns(server);
		DungeonsMod.LOGGER.info("Run {} of {} started on {} with {} Participant(s)",
				run.id(), run.dungeonName(), run.difficulty().displayName(), participants.size());
		RunScores.start(run, participants);
		RoomController.start(server, run, dungeon);
		StoryTeller.runStarted(server, run);
		TriggerFiring.start(server, run, dungeon);
	}

	/** Ends timed-out Runs and refreshes the Participants' timer. Call once per server tick. */
	public static void tick(MinecraftServer server) {
		DungeonsServer state = DungeonsServer.get();
		long now = server.getTickCount();
		// A Boss that never finished dying is a Victory all the same, with its loot ceremony.
		state.runs().all().stream().filter(run -> state.runs().isBossGone(run.id(), now))
				.forEach(run -> LootCeremony.start(server, run));
		for (RunEnd end : state.runs().tick(now)) {
			finish(server, end);
		}
		for (Run run : state.runs().all()) {
			state.runs().defeatIfNoneLiving(run.id(), Participants.party(server, run), now)
					.ifPresent(end -> finish(server, end));
		}
		for (Run run : state.runs().all()) {
			if (state.runs().isLooting(run.id())) {
				continue; // won: the time doesn't matter any more
			}
			RunTimerSounds.at(run.remainingTicks(now))
					.ifPresent(cue -> Sounds.play(Participants.online(server, run), cue));
		}
		if (now % ACTION_BAR_REFRESH_TICKS != 0) {
			return;
		}
		for (Run run : state.runs().all()) {
			long remaining = run.remainingTicks(now);
			Look look = Look.of(run.dungeonName());
			KrampusBoss boss = state.bosses().get(run.id());
			boolean guarded = boss != null && boss.announcesGuard();
			Optional<String> objective = CastleGuards.objective(run.id())
					.or(() -> Optional.ofNullable(state.runRooms().get(run.id())).flatMap(RunRooms::ornaments));
			Optional<String> presents = Presents.of(run).map(Presents::counter);
			for (ServerPlayer player : Participants.online(server, run)) {
				player.sendOverlayMessage(LootCeremony.overlay(run, player, look)
						.or(() -> Spectating.overlay(server, run, player, remaining))
						.or(() -> Entrances.overlay(run, player))
						.orElseGet(() -> guarded ? Messages.bossGuarded(look, boss.minions().size(), remaining)
								: Messages.runTimer(look, run.difficulty(), remaining, objective, presents)));
			}
		}
	}

	/**
	 * Applies a Run's end: title, then every online Participant goes out. The Dungeon is already unlocked
	 * in the rules core. Offline Participants keep their Run data and are sent out on login ({@link #onJoin}).
	 */
	public static void finish(MinecraftServer server, RunEnd end) {
		Run run = end.run();
		Look look = Look.of(run.dungeonName());
		// Before the Rooms end: the score reads them.
		Optional<RunScore> score = RunScores.finish(server, run, end);
		// With a loot ceremony the Victory was announced before it.
		boolean announced = end.cause() == EndCause.VICTORY && LootCeremony.isOn(run.id());
		for (ServerPlayer player : Participants.online(server, run)) {
			switch (end.cause()) {
				case VICTORY -> {
					if (!announced) {
						Messages.victoryTitle(player, look, run.difficulty(), end.elapsedTicks());
					}
				}
				case TIME_UP -> Messages.timeUpTitle(player, look, run.difficulty());
				case DEFEATED -> Messages.defeatedTitle(player, look, run.difficulty());
				case CANCELLED -> player.sendSystemMessage(look.message(ADMIN_CANCELLED));
			}
			sendOut(server, player);
			// After the teleport, so it plays where the player now is.
			Sounds.play(player, switch (end.cause()) {
				case VICTORY -> announced ? SoundMoment.RUN_TELEPORT : SoundMoment.VICTORY;
				case TIME_UP -> SoundMoment.TIME_UP;
				case DEFEATED -> SoundMoment.DEFEATED;
				case CANCELLED -> SoundMoment.RUN_CANCELLED;
			});
			score.ifPresent(s -> RunScores.announce(player, look, s));
			if (end.cause() == EndCause.VICTORY && StoryTeller.isTold(run)) {
				Messages.credits(look).forEach(player::sendSystemMessage);
			}
		}
		saveActiveRuns(server);
		CooldownsData.runEnded(server, end);
		DungeonsMod.LOGGER.info("Run {} of {} ended: {}", run.id(), run.dungeonName(), end.cause());
		DungeonsServer.get().dungeons().get(run.dungeonName())
				.ifPresent(dungeon -> DungeonsServer.get().board(dungeon).runEnded());
		Presents.runEnded(server, end);
		RoomController.runEnded(server, run);
		TriggerFiring.runEnded(server, run);
	}

	/** {@code /dungeon <name> stop}: ends the Dungeon's active Run as Cancelled (refused if there is none). */
	public static void stop(MinecraftServer server, String dungeonName) throws DungeonException {
		DungeonsServer state = DungeonsServer.get();
		RunEnd end = state.runs().stop(dungeonName, server.getTickCount());
		// Participants offline now are told on their next login (saved, so it survives a restart).
		state.restartCancels().adminStopped(end.run().id(), Participants.party(server, end.run()));
		state.saveRestartCancels(server);
		finish(server, end);
	}

	/**
	 * {@code ServerPlayerEvents.JOIN} (SPEC.md section 4, Disconnect and reconnect): a Participant of the
	 * still-active Run continues (a fallen one is re-attached by {@link Spectating#tick}); one whose Run ended
	 * while they were offline is sent out, with the restart or admin-cancel notice if it was cancelled.
	 */
	public static void onJoin(ServerPlayer player) {
		DungeonsServer state = DungeonsServer.current();
		if (state == null) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		ParticipantState saved = player.getAttached(PARTICIPANT);
		Reconnect decision = Reconnect.of(player.getUUID(), saved, state.runs(), state.restartCancels());
		if (decision == Reconnect.NOT_IN_A_RUN) {
			return;
		}
		DungeonsMod.LOGGER.info("{} logged in with Run {}: {}", player.getName().getString(), saved.runId(), decision);
		switch (decision) {
			case SEND_OUT -> sendOut(server, player);
			case SEND_OUT_RESTART_CANCELLED -> sendOutWithNotice(server, state, player, saved, RESTART_CANCELLED);
			case SEND_OUT_ADMIN_CANCELLED -> sendOutWithNotice(server, state, player, saved, ADMIN_CANCELLED);
			default -> {
				// CONTINUE / SPECTATE_AGAIN: nothing to change; Spectating.tick sets the camera again.
			}
		}
	}

	private static void sendOutWithNotice(MinecraftServer server, DungeonsServer state, ServerPlayer player,
			ParticipantState saved, String notice) {
		sendOut(server, player);
		player.sendSystemMessage(Chat.message(notice));
		state.restartCancels().sentOut(saved.runId(), player.getUUID());
		state.saveRestartCancels(server);
	}

	/** Teleports a player to their saved Exit Point, restores their game mode and clears their Run data. */
	static void sendOut(MinecraftServer server, ServerPlayer player) {
		ParticipantState saved = player.getAttached(PARTICIPANT);
		if (saved == null) {
			return;
		}
		Spectating.release(player);
		teleport(server, player, saved.exit());
		player.setGameMode(GameType.valueOf(saved.savedMode().name()));
		if (saved.fallen()) {
			recover(player);
		}
		player.removeAttached(PARTICIPANT);
	}

	/** A fallen Participant coming out: full health and hunger, no status effects (living ones come out as they are). */
	static void recover(ServerPlayer player) {
		player.setHealth(player.getMaxHealth());
		player.getFoodData().setFoodLevel(20);
		player.getFoodData().setSaturation(5f);
		player.removeAllEffects();
		player.clearFire();
		player.setTicksFrozen(0);
		player.setAirSupply(player.getMaxAirSupply());
	}

	/** {@code [Dungeons] <text>} to every online op (level 2), and the log. */
	public static void warnOps(MinecraftServer server, String text) {
		DungeonsMod.LOGGER.warn(text);
		ops(server).forEach(op -> op.sendSystemMessage(Chat.message(text)));
	}

	/** Every online op (level 2). */
	public static List<ServerPlayer> ops(MinecraftServer server) {
		return server.getPlayerList().getPlayers().stream()
				.filter(player -> player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)).toList();
	}

	/** The time left as shown to others; empty once the Run is won, as it doesn't matter any more. */
	static OptionalLong timeLeft(Run run, MinecraftServer server) {
		return DungeonsServer.get().runs().isLooting(run.id()) ? OptionalLong.empty()
				: OptionalLong.of(run.remainingTicks(server.getTickCount()));
	}

	private static void saveActiveRuns(MinecraftServer server) {
		ActiveRunsData.get(server).set(DungeonsServer.get().runs().all());
	}

	/** The dimension id of a level, such as {@code minecraft:overworld}. */
	public static String dimensionOf(Level level) {
		return level.dimension().identifier().toString();
	}

	/** The dimension id of the level a player is in. */
	public static String dimensionOf(ServerPlayer player) {
		return dimensionOf(player.level());
	}

	/** Where an entity is, without where it looks. */
	public static Point positionOf(Entity entity) {
		return new Point(dimensionOf(entity.level()), entity.getX(), entity.getY(), entity.getZ(), 0f, 0f);
	}

	/** The level of a dimension id such as {@code minecraft:overworld}, or {@code null}. */
	public static ServerLevel level(MinecraftServer server, String dimension) {
		Identifier id = Identifier.tryParse(dimension);
		return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
	}

	public static void teleport(MinecraftServer server, ServerPlayer player, Point point) {
		ServerLevel level = level(server, point.dimension());
		if (level == null) {
			DungeonsMod.LOGGER.error("Can't teleport {}: dimension {} doesn't exist",
					player.getName().getString(), point.dimension());
			return;
		}
		player.stopRiding();
		player.teleportTo(level, point.x(), point.y(), point.z(), Set.of(), point.yaw(), point.pitch(), true);
	}
}
