package se.metacraft.winter_dungeons.mc.run;

import se.metacraft.winter_dungeons.core.run.KillingBlow;
import se.metacraft.winter_dungeons.core.run.ParticipantState;
import se.metacraft.winter_dungeons.core.run.Party;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.SpectatorMode;
import se.metacraft.winter_dungeons.core.run.Spectators;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import se.metacraft.winter_dungeons.mc.util.Look;
import se.metacraft.winter_dungeons.mc.util.Messages;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Falling and spectating (SPEC.md section 4, Falling): a killing blow on a Participant is cancelled and they
 * become a Spectator following a living Participant, either with the camera attached ({@link SpectatorMode#LOCK})
 * or as a free camera pulled back within 8 blocks ({@link SpectatorMode#FALLBACK}). The mode comes from
 * {@code config/dungeons.json} and applies from the next tick after {@code /dungeon reload}.
 *
 * <p>Target choice is {@link Spectators} (rules core). The mixins in {@code se.metacraft.winter_dungeons.mc.mixin} call
 * {@link #isManaged}, {@link #isLocked} and {@link #cycle}.
 */
public final class Spectating {
	private Spectating() {
	}

	/** Blocks portals and containers for managed spectators. Register before {@code DifficultyBoards.init()}. */
	public static void init() {
		// Portals and block containers: ServerPlayerGameMode.useItemOn's spectator branch runs after this callback.
		UseBlockCallback.EVENT.register((player, level, hand, hit) ->
				player instanceof ServerPlayer sp && isManaged(sp) ? InteractionResult.FAIL : InteractionResult.PASS);
		// Entity containers (chest minecarts etc.): spectators reach Player.interactOn.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
				player instanceof ServerPlayer sp && isManaged(sp) ? InteractionResult.FAIL : InteractionResult.PASS);
	}

	/** A fallen Participant of an active Run who is in Spectator mode, or a visitor. Spectator blocks apply to them. */
	public static boolean isManaged(ServerPlayer player) {
		DungeonsServer state = DungeonsServer.current();
		if (state == null || !player.isSpectator()) {
			return false;
		}
		if (Visitors.isVisiting(player)) {
			return true;
		}
		ParticipantState saved = player.getAttached(RunController.PARTICIPANT);
		return saved != null && saved.fallen() && state.runs().isActive(saved.runId());
	}

	/** Managed, and the camera lock is the configured mode; visitors are always locked (sneaking ends their visit). */
	public static boolean isLocked(ServerPlayer player) {
		return isManaged(player) && (Visitors.isVisiting(player)
				|| DungeonsServer.get().config().spectatorMode() == SpectatorMode.LOCK);
	}

	/** {@code ServerLivingEntityEvents.ALLOW_DEATH}: returns {@code false} to cancel a Participant's death. */
	public static boolean allowDeath(LivingEntity entity, DamageSource source) {
		DungeonsServer state = DungeonsServer.current();
		if (!(entity instanceof ServerPlayer player) || state == null) {
			return true;
		}
		if (Visitors.isVisiting(player)) { // /kill: nothing of theirs may drop in the Dungeon
			player.setHealth(1f);
			Visitors.leave(player);
			return false;
		}
		ParticipantState saved = player.getAttached(RunController.PARTICIPANT);
		Optional<Run> run = saved == null ? Optional.empty()
				: state.runs().runOf(player.getUUID()).filter(r -> r.id().equals(saved.runId()));
		return switch (KillingBlow.of(saved, run.isPresent())) {
			case DIE -> true;
			case ALREADY_FALLEN -> {
				player.setHealth(1f);
				yield false;
			}
			case FALL -> {
				fall(player, saved, run.get());
				yield false;
			}
		};
	}

	/** Keeps every item, armour and XP: only health, motion and game mode change; the fallen flag is saved. */
	private static void fall(ServerPlayer player, ParticipantState saved, Run run) {
		MinecraftServer server = player.level().getServer();
		Component deathMessage = player.getCombatTracker().getDeathMessage();
		player.setHealth(1f);
		player.clearFire();
		player.resetFallDistance();
		player.setDeltaMovement(Vec3.ZERO);
		player.stopRiding();
		player.setAttached(RunController.PARTICIPANT, saved.fall());
		player.setGameMode(GameType.SPECTATOR);
		RunItems.giveUp(player);
		List<ServerPlayer> participants = Participants.online(server, run);
		for (ServerPlayer participant : participants) {
			participant.sendSystemMessage(deathMessage);
		}
		Sounds.play(participants, SoundMoment.PARTICIPANT_FELL_HIT);
		Sounds.play(participants, SoundMoment.PARTICIPANT_FELL_BELL);
		DungeonsMod.LOGGER.info("Run {} of {}: {} fell ({})", run.id(), run.dungeonName(),
				player.getName().getString(), deathMessage.getString());
		DungeonsServer state = DungeonsServer.get();
		state.spectators().forget(player.getUUID());
		state.respawns().fell(player.getUUID(), server.getTickCount());
		RunScores.fell(run.id(), player.getUUID());
		state.spectators().target(player.getUUID(), Participants.party(server, run))
				.flatMap(id -> Participants.player(server, id))
				.ifPresent(target -> apply(player, target, state.config().spectatorMode()));
	}

	/**
	 * Keeps each managed spectator on a living target (switching when it falls or leaves), and respawns them
	 * next to it once their 30 seconds are up ({@link se.metacraft.winter_dungeons.core.run.Respawns}). Call every tick.
	 */
	public static void tick(MinecraftServer server) {
		DungeonsServer state = DungeonsServer.get();
		SpectatorMode mode = state.config().spectatorMode();
		for (Run run : state.runs().all()) {
			Party party = null;
			for (ServerPlayer player : Participants.online(server, run)) {
				if (!isManaged(player) || !player.connection.hasClientLoaded()) {
					continue;
				}
				if (party == null) {
					party = Participants.party(server, run);
				}
				Optional<ServerPlayer> target = state.spectators().target(player.getUUID(), party)
						.flatMap(id -> Participants.player(server, id));
				if (target.isPresent() && state.respawns().due(player.getUUID(), party, server.getTickCount())) {
					respawn(player, run, target.get());
					party = null;
				} else if (target.isPresent()) {
					maintain(player, target.get(), mode);
				} else if (player.getCamera() != player) {
					player.setCamera(player);
				}
			}
		}
	}

	/** Left click from a managed spectator: switch to the next living Participant. */
	public static void cycle(ServerPlayer player) {
		if (Visitors.isVisiting(player)) {
			Visitors.cycle(player);
			return;
		}
		DungeonsServer state = DungeonsServer.get();
		MinecraftServer server = player.level().getServer();
		state.runs().runOf(player.getUUID()).ifPresent(run -> {
			state.spectators().cycle(player.getUUID(), Participants.party(server, run))
					.flatMap(id -> Participants.player(server, id))
					.ifPresent(target -> {
						apply(player, target, state.config().spectatorMode());
						long now = server.getTickCount();
						player.sendOverlayMessage(Messages.spectating(Look.of(run.dungeonName()), target,
								state.respawns().remainingTicks(player.getUUID(), now), run.remainingTicks(now)));
					});
		});
	}

	/** The spectating action bar for a managed spectator with a target, otherwise empty. */
	static Optional<Component> overlay(MinecraftServer server, Run run, ServerPlayer player, long remainingTicks) {
		if (!isManaged(player)) {
			return Optional.empty();
		}
		DungeonsServer state = DungeonsServer.get();
		long respawnTicks = state.respawns().remainingTicks(player.getUUID(), server.getTickCount());
		return state.spectators().target(player.getUUID(), Participants.party(server, run))
				.flatMap(id -> Participants.player(server, id))
				.map(target -> Messages.spectating(Look.of(run.dungeonName()), target,
						respawnTicks, remainingTicks));
	}

	/** At the end of the Run: detach the camera and forget the target. */
	static void release(ServerPlayer player) {
		if (player.getCamera() != player) {
			player.setCamera(player);
		}
		DungeonsServer.get().spectators().forget(player.getUUID());
		DungeonsServer.get().respawns().forget(player.getUUID());
	}

	/**
	 * Brings a fallen Participant back next to the living Participant they were spectating: Adventure mode
	 * (as at Run start), full health and hunger, effects cleared, and living again for Triggers and the Run.
	 */
	private static void respawn(ServerPlayer player, Run run, ServerPlayer target) {
		ParticipantState saved = player.getAttached(RunController.PARTICIPANT);
		if (saved == null) {
			return;
		}
		revive(player, saved);
		teleportTo(player, target);
		MinecraftServer server = player.level().getServer();
		List<ServerPlayer> participants = Participants.online(server, run);
		Component message = Messages.respawned(Look.of(run.dungeonName()), player.getName().getString());
		for (ServerPlayer participant : participants) {
			participant.sendSystemMessage(message);
		}
		Sounds.play(player, SoundMoment.RUN_TELEPORT);
		DungeonsMod.LOGGER.info("Run {} of {}: {} respawned next to {}", run.id(), run.dungeonName(),
				player.getName().getString(), target.getName().getString());
	}

	/** Living again where they are: Adventure mode, full health and hunger, effects cleared. */
	public static void revive(ServerPlayer player, ParticipantState saved) {
		release(player);
		player.setAttached(RunController.PARTICIPANT, saved.revive());
		player.setGameMode(GameType.ADVENTURE);
		RunController.recover(player);
		player.resetFallDistance();
		player.setDeltaMovement(Vec3.ZERO);
	}

	/** Attach to (lock) or move next to (fallback) the target right away. */
	private static void apply(ServerPlayer spectator, ServerPlayer target, SpectatorMode mode) {
		if (mode == SpectatorMode.LOCK) {
			if (spectator.level() != target.level()) {
				// Another dimension: move the body first (this resets the camera client-side), then attach.
				spectator.setCamera(spectator);
				teleportTo(spectator, target);
			}
			if (spectator.getCamera() != target) {
				spectator.setCamera(target);
			}
		} else {
			if (spectator.getCamera() != spectator) {
				spectator.setCamera(spectator);
			}
			teleportTo(spectator, target);
		}
	}

	/** Per-tick correction: re-attach after vanilla detached (target death, reconnect, dimension change). */
	private static void maintain(ServerPlayer spectator, ServerPlayer target, SpectatorMode mode) {
		if (mode == SpectatorMode.LOCK) {
			if (spectator.level() != target.level() || spectator.getCamera() != target) {
				apply(spectator, target, mode);
			}
			return;
		}
		if (spectator.getCamera() != spectator) {
			spectator.setCamera(spectator);
		}
		double radius = SpectatorMode.FALLBACK_RADIUS;
		if (spectator.level() != target.level() || spectator.distanceToSqr(target) > radius * radius) {
			teleportTo(spectator, target);
		}
	}

	private static void teleportTo(ServerPlayer spectator, ServerPlayer target) {
		spectator.teleportTo(target.level(), target.getX(), target.getY(), target.getZ(), Set.of(),
				spectator.getYRot(), spectator.getXRot(), true);
	}
}
