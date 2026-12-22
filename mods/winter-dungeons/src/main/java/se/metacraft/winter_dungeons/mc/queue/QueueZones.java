package se.metacraft.winter_dungeons.mc.queue;

import se.metacraft.winter_dungeons.core.board.DifficultyChange;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.queue.AllowedItems;
import se.metacraft.winter_dungeons.core.queue.QueueCountdown;
import se.metacraft.winter_dungeons.core.queue.QueuePlayer;
import se.metacraft.winter_dungeons.core.queue.QueueSnapshot;
import se.metacraft.winter_dungeons.core.queue.QueueStatus;
import se.metacraft.winter_dungeons.core.run.Runs;
import se.metacraft.winter_dungeons.core.run.Story;
import se.metacraft.winter_dungeons.core.setup.IncompleteRooms;
import se.metacraft.winter_dungeons.core.setup.SetupOutline;
import se.metacraft.winter_dungeons.core.setup.ZoneOutline;
import se.metacraft.winter_dungeons.core.sound.SoundCue;
import se.metacraft.winter_dungeons.core.util.Clock;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.command.ShowOutlines;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.StoryTeller;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import se.metacraft.winter_dungeons.mc.util.Chat;
import se.metacraft.winter_dungeons.mc.util.Look;
import se.metacraft.winter_dungeons.mc.util.Messages;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Each tick, turns who stands in each Queue Zone into a {@link QueueSnapshot}, feeds the Dungeon's
 * {@link QueueCountdown}, shows the result and starts the Run at 0 (SPEC.md section 2).
 */
public final class QueueZones {
	private static final int TELL_OPS_TICKS = 20;

	private QueueZones() {
	}

	public static void tick(MinecraftServer server) {
		DungeonsServer state = DungeonsServer.get();
		long now = server.getTickCount();
		AllowedItems allowed = AllowedItemsTag.current();
		for (Dungeon dungeon : state.dungeons().all()) {
			tick(server, state, dungeon, allowed, now);
			if (now % TELL_OPS_TICKS == 0) {
				tellOps(server, state, dungeon);
			}
		}
	}

	/** Why nobody is let in, although the Dungeon is open. */
	private static void tellOps(MinecraftServer server, DungeonsServer state, Dungeon dungeon) {
		List<ServerPlayer> ops = RunController.ops(server);
		Set<UUID> toTell = new HashSet<>(Set.of(Util.NIL_UUID)); // the log
		ops.forEach(op -> toTell.add(op.getUUID()));
		Set<UUID> told = state.incompleteRooms().toTell(dungeon, toTell);
		if (!told.isEmpty()) {
			String notice = IncompleteRooms.notice(dungeon.name(), dungeon.missingRoomParts());
			if (told.contains(Util.NIL_UUID)) {
				DungeonsMod.LOGGER.warn(notice);
			}
			ops.stream().filter(op -> told.contains(op.getUUID())).forEach(op -> op.sendSystemMessage(Chat.message(notice)));
		}
	}

	private static void tick(MinecraftServer server, DungeonsServer state, Dungeon dungeon, AllowedItems allowed,
			long now) {
		QueueCountdown countdown = state.countdown(dungeon);
		BlockBox zone = dungeon.queueZone();
		if (zone == null) {
			countdown.restart();
			return;
		}
		Runs runs = state.runs();
		Map<UUID, ServerPlayer> inZone = playersIn(server, dungeon).stream()
				.collect(Collectors.toMap(ServerPlayer::getUUID, Function.identity()));
		// Who has just played stands there uncounted, so the others can start without them.
		Map<UUID, Long> coolingDown = new HashMap<>();
		inZone.forEach((id, player) -> {
			long left = CooldownsData.ticksLeft(server, dungeon, player);
			if (left > 0 && RunController.modeOf(player).countsInQueue()) {
				coolingDown.put(id, left);
			}
		});
		Map<UUID, QueuePlayer> players = inZone.values().stream()
				.filter(p -> !coolingDown.containsKey(p.getUUID()))
				.map(p -> new QueuePlayer(p.getUUID(), RunController.modeOf(p),
						allowed.restricted(AllowedItemsTag.slots(p))))
				.collect(Collectors.toMap(QueuePlayer::id, Function.identity()));

		boolean locked = runs.isLocked(dungeon.name());
		boolean open = dungeon.letsPlayersIn();
		boolean ready = !open || locked || players.isEmpty() || state.preparation().isReady(server, dungeon);
		QueueStatus status = countdown.tick(new QueueSnapshot(open, locked, List.copyOf(players.values()),
				dungeon.maxPlayers(), Clock.ticks(state.config().countdownSeconds()), ready));
		if (status.phase() == QueueStatus.Phase.COUNTING || status.phase() == QueueStatus.Phase.PREPARING) {
			state.preparation().begin(server, dungeon);
		}
		if (status.phase() == QueueStatus.Phase.COUNTING && status.secondsLeft() <= Story.QUEUE_SECONDS) {
			StoryTeller.queueEnding(server, dungeon, status.counted().stream().map(inZone::get).toList());
		}
		List<SoundCue> sounds = state.queueSounds(dungeon).tick(status);
		if (!sounds.isEmpty()) {
			List<ServerPlayer> hearing = ZoneOutline.viewers(status).stream().map(inZone::get).toList();
			sounds.forEach(cue -> Sounds.play(hearing, cue));
		}
		Difficulty difficulty = state.selectedDifficulty(dungeon);
		showZoneOutline(dungeon, status, inZone, now);

		if (status.phase() == QueueStatus.Phase.START) {
			RunController.start(server, dungeon, difficulty, status.counted().stream().map(inZone::get).toList());
			return;
		}
		boolean refresh = status.phase() == QueueStatus.Phase.COUNTING
				? status.remainingTicks() % RunController.ACTION_BAR_REFRESH_TICKS == 0
				: now % RunController.ACTION_BAR_REFRESH_TICKS == 0;
		Optional<DifficultyChange> announcement = state.board(dungeon).announcement(now);
		Look look = Look.of(dungeon);
		if (refresh && announcement.isPresent()) {
			// "Alex set difficulty to Hard – countdown restarted" replaces the zone's text for a moment, whatever
			// the phase (also while restricted items block the countdown).
			Component message = Messages.difficultyChanged(look, announcement.get());
			inZone.values().forEach(p -> p.sendOverlayMessage(message));
		} else if (refresh) {
			Component message = switch (status.phase()) {
				case CLOSED -> Messages.closed(look);
				case LOCKED -> Messages.inProgress(look,
						runs.active(dungeon.name()).map(r -> r.remainingTicks(now)).orElse(0L),
						state.board(dungeon).spectatorsAllowed());
				case COUNTING -> Messages.countdown(look, difficulty, status);
				case PREPARING -> Messages.preparing(look);
				default -> null;
			};
			if (status.phase() == QueueStatus.Phase.BLOCKED) {
				// The carrier sees which items; everyone else counted sees who is blocking.
				Component waiting = Messages.waiting(look, status.blockers().stream()
						.map(id -> inZone.get(id).getName().getString())
						.toList());
				for (UUID id : status.counted()) {
					List<String> items = players.get(id).restrictedItems();
					inZone.get(id).sendOverlayMessage(items.isEmpty() ? waiting
							: Messages.restrictedItems(look, items.stream().map(AllowedItemsTag::name).toList()));
				}
			} else if (message != null) {
				status.counted().forEach(id -> inZone.get(id).sendOverlayMessage(message));
			}
			coolingDown.forEach((id, left) -> inZone.get(id).sendOverlayMessage(Messages.coolingDown(look, left)));
			if (!status.full().isEmpty()) {
				Component full = Messages.full(look, dungeon.maxPlayers().orElse(status.counted().size()));
				status.full().forEach(id -> inZone.get(id).sendOverlayMessage(full));
			}
		}
	}

	/** Green or red outline for the zone's counted (and full-zone) players only (SPEC.md section 13). */
	private static void showZoneOutline(Dungeon dungeon, QueueStatus status, Map<UUID, ServerPlayer> inZone, long now) {
		if (now % ShowOutlines.REFRESH_TICKS != 0) {
			return;
		}
		Optional<ZoneOutline> colour = ZoneOutline.of(status);
		if (colour.isEmpty()) {
			return;
		}
		SetupOutline outline = SetupOutline.queueZone(dungeon);
		for (UUID id : ZoneOutline.viewers(status)) {
			ShowOutlines.sendZoneOutline(inZone.get(id), outline, colour.get());
		}
	}

	/** Online players inside the Dungeon's Queue Zone box (any game mode) who aren't in an active Run. */
	public static List<ServerPlayer> playersIn(MinecraftServer server, Dungeon dungeon) {
		BlockBox zone = dungeon.queueZone();
		if (zone == null) {
			return List.of();
		}
		Runs runs = DungeonsServer.get().runs();
		return server.getPlayerList().getPlayers().stream()
				.filter(p -> runs.runOf(p.getUUID()).isEmpty())
				.filter(p -> zone.contains(RunController.dimensionOf(p), p.getX(), p.getY(), p.getZ()))
				.toList();
	}

	/** Players in the zone who count (Survival or Adventure, and not cooling down), as the countdown sees them. */
	public static List<ServerPlayer> countedPlayersIn(MinecraftServer server, Dungeon dungeon) {
		return playersIn(server, dungeon).stream().filter(p -> RunController.modeOf(p).countsInQueue())
				.filter(p -> CooldownsData.ticksLeft(server, dungeon, p) == 0).toList();
	}
}
