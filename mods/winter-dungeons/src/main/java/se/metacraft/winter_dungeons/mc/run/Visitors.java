package se.metacraft.winter_dungeons.mc.run;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.SpectatorMode;
import se.metacraft.winter_dungeons.core.run.VisitorState;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import se.metacraft.winter_dungeons.mc.util.Codecs;
import se.metacraft.winter_dungeons.mc.util.Look;
import se.metacraft.winter_dungeons.mc.util.Messages;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Players who watch somebody else's Run (SPEC.md section 25). They see through a living Participant's eyes, as the
 * fallen do ({@link Spectating}, which also keeps them from using anything), but always with the camera attached, and
 * sneaking brings them back to where they stood. They are never Participants.
 */
public final class Visitors {
	/** Persistent, so whoever was spectating when the server stopped is still put back. */
	private static final AttachmentType<VisitorState> VISITOR = AttachmentRegistry.create(
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "visitor"),
			builder -> builder.persistent(Codecs.VISITOR).copyOnDeath());

	private Visitors() {
	}

	/** Forces the attachment type to register during mod initialisation. */
	public static void init() {
	}

	public static boolean isVisiting(ServerPlayer player) {
		return player.hasAttached(VISITOR);
	}

	/** Who is watching this Run. */
	static List<ServerPlayer> of(MinecraftServer server, Run run) {
		return server.getPlayerList().getPlayers().stream().filter(player -> {
			VisitorState saved = player.getAttached(VISITOR);
			return saved != null && saved.runId().equals(run.id());
		}).toList();
	}

	/** Starts watching the Run. */
	public static void start(ServerPlayer player, Run run) {
		if (isVisiting(player) || player.hasAttached(RunController.PARTICIPANT)) {
			return;
		}
		Point back = new Point(RunController.dimensionOf(player), player.getX(), player.getY(), player.getZ(),
				player.getYRot(), player.getXRot());
		player.setAttached(VISITOR, new VisitorState(run.id(), RunController.modeOf(player), back));
		player.stopRiding();
		player.setGameMode(GameType.SPECTATOR);
		Sounds.play(player, SoundMoment.RUN_TELEPORT);
		DungeonsMod.LOGGER.info("Run {} of {}: {} is spectating", run.id(), run.dungeonName(),
				player.getName().getString());
	}

	/** Keeps every visitor's camera on their target; brings them back when they sneak or the Run is over. */
	public static void tick(MinecraftServer server) {
		DungeonsServer state = DungeonsServer.get();
		boolean showText = server.getTickCount() % RunController.ACTION_BAR_REFRESH_TICKS == 0;
		for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
			if (!isVisiting(player)) {
				continue;
			}
			Optional<Run> run = run(player);
			if (run.isEmpty() || player.isShiftKeyDown() || !player.isSpectator()) {
				leave(player);
				continue;
			}
			if (!player.connection.hasClientLoaded()) {
				continue;
			}
			state.spectators().target(player.getUUID(), Participants.party(server, run.get()))
					.flatMap(id -> Participants.player(server, id))
					.ifPresent(target -> {
						follow(player, target.getCamera());
						if (showText) {
							showTarget(player, run.get(), target);
						}
					});
		}
	}

	/** Left click: the next living Participant. */
	static void cycle(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		run(player).ifPresent(run -> DungeonsServer.get().spectators()
				.cycle(player.getUUID(), Participants.party(server, run))
				.flatMap(id -> Participants.player(server, id))
				.ifPresent(target -> showTarget(player, run, target)));
	}

	/** Back to where they stood, in their old game mode. */
	static void leave(ServerPlayer player) {
		VisitorState saved = player.getAttached(VISITOR);
		if (saved == null) {
			return;
		}
		Spectating.release(player);
		RunController.teleport(player.level().getServer(), player, saved.back());
		player.setGameMode(GameType.valueOf(saved.savedMode().name()));
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
		player.removeAttached(VISITOR);
	}

	/** {@code ServerPlayerEvents.JOIN}: logging out, or the server stopping, ends the visit. */
	public static void onJoin(ServerPlayer player) {
		leave(player);
	}

	private static Optional<Run> run(ServerPlayer player) {
		VisitorState saved = player.getAttached(VISITOR);
		return saved == null ? Optional.empty()
				: DungeonsServer.get().runs().all().stream().filter(run -> run.id().equals(saved.runId())).findFirst();
	}

	/**
	 * Looks through {@code view}: the target, or the camera of a scene the target is watching. A client ignores a
	 * camera it doesn't know yet, and loses one that is teleported away: until it is tracked, the visitor only stays near.
	 */
	private static void follow(ServerPlayer player, Entity view) {
		boolean known = PlayerLookup.tracking(view).contains(player);
		if (player.getCamera() != player && (player.getCamera() != view || !known)) {
			player.setCamera(player);
		}
		double radius = SpectatorMode.FALLBACK_RADIUS;
		if (player.level() != view.level() || player.distanceToSqr(view) > radius * radius) {
			player.teleportTo((ServerLevel) view.level(), view.getX(), view.getY(), view.getZ(), Set.of(),
					view.getYRot(), view.getXRot(), true);
		} else if (known && player.getCamera() != view) {
			player.setCamera(view);
		}
	}

	private static void showTarget(ServerPlayer player, Run run, ServerPlayer target) {
		player.sendOverlayMessage(Messages.visiting(Look.of(run.dungeonName()), target,
				RunController.timeLeft(run, player.level().getServer())));
	}
}
