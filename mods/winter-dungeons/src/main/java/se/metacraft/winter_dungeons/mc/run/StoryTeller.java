package se.metacraft.winter_dungeons.mc.run;

import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.ValleyLayout;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.Story;
import se.metacraft.winter_dungeons.core.util.Clock;
import se.metacraft.winter_dungeons.mc.castle.CastleGuards;
import se.metacraft.winter_dungeons.mc.util.Look;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tells the {@link Story} in chat (user, 2026-12-11): in the Queue Zone, in the village at the start, in the castle's
 * basin (see {@link CastleGuards}), on coming into the globe before the maze, and at the arena. Only for Dungeons played in the Snowy Valley, the story's place.
 */
public final class StoryTeller {
	/** How soon somebody who steps out of the Queue Zone and in again hears Santa again. */
	private static final long QUEUE_AGAIN_TICKS = Clock.ticks(300);
	/** The village chapter waits for the start title to go. */
	private static final int VILLAGE_DELAY = 60;

	private record Pending(UUID player, String dungeon, Story.Line line, long due) {
	}

	private static final List<Pending> PENDING = new ArrayList<>();
	private static final Map<UUID, Long> QUEUE_TOLD = new HashMap<>();
	/** Per Run, the chapters already told. */
	private static final Map<UUID, Set<Story.Chapter>> TOLD = new HashMap<>();

	private StoryTeller() {
	}

	static boolean isTold(Dungeon dungeon) {
		return dungeon.start() != null && ValleyLayout.DIMENSION.equals(dungeon.start().dimension());
	}

	static boolean isTold(Run run) {
		return ValleyLayout.DIMENSION.equals(run.start().dimension());
	}

	/** The last seconds of the countdown (user, 2026-12-13: not as soon as they come in). Call every tick of them. */
	public static void queueEnding(MinecraftServer server, Dungeon dungeon, Collection<ServerPlayer> players) {
		if (!isTold(dungeon)) {
			return;
		}
		long now = server.getTickCount();
		for (ServerPlayer player : players) {
			Long last = QUEUE_TOLD.get(player.getUUID());
			if (last == null || now - last >= QUEUE_AGAIN_TICKS || now < last) {
				QUEUE_TOLD.put(player.getUUID(), now);
				tell(List.of(player.getUUID()), dungeon.name(), Story.Chapter.QUEUE, now);
			}
		}
	}

	/** At Run start: the village. */
	static void runStarted(MinecraftServer server, Run run) {
		if (isTold(run)) {
			once(server, run, Story.Chapter.VILLAGE, VILLAGE_DELAY);
		}
	}

	/** Every tick of a Run's maze: the chapter once somebody is in the globe or the grid. */
	public static void mazeTick(MinecraftServer server, Run run, List<BlockBox> areas) {
		Set<Story.Chapter> told = TOLD.get(run.id());
		if (!isTold(run) || told != null && told.contains(Story.Chapter.MAZE)) {
			return;
		}
		for (ServerPlayer player : Participants.living(server, run)) {
			Point at = RunController.positionOf(player);
			int x = (int) Math.floor(at.x());
			int y = (int) Math.floor(at.y());
			int z = (int) Math.floor(at.z());
			if (areas.stream().anyMatch(box -> box.contains(at.dimension(), x, y, z))) {
				once(server, run, Story.Chapter.MAZE, 0);
				return;
			}
		}
	}

	/** The arena's cut scene: who is it, then Krampus. */
	public static void arena(MinecraftServer server, Run run, Story.Chapter chapter) {
		if (isTold(run)) {
			once(server, run, chapter, 0);
		}
	}

	/** A chapter told once per Run when something happens, e.g. the castle's basin entered or the Frost Golem dead. */
	public static void chapter(MinecraftServer server, Run run, Story.Chapter chapter) {
		if (isTold(run)) {
			once(server, run, chapter, 0);
		}
	}

	/** Santa says something to the party now, e.g. that a gate or door has opened. */
	public static void santa(MinecraftServer server, Run run, String text) {
		Look look = Look.of(run.dungeonName());
		Component line = line(look, new Story.Line(Story.Voice.SANTA, text));
		Participants.online(server, run).forEach(player -> player.sendSystemMessage(line));
	}

	public static void runEnded(Run run) {
		TOLD.remove(run.id());
		PENDING.removeIf(p -> run.participants().contains(p.player()) && p.dungeon().equals(run.dungeonName()));
	}

	private static void once(MinecraftServer server, Run run, Story.Chapter chapter, int delay) {
		if (TOLD.computeIfAbsent(run.id(), id -> EnumSet.noneOf(Story.Chapter.class)).add(chapter)) {
			tell(run.participants(), run.dungeonName(), chapter, server.getTickCount() + delay);
		}
	}

	private static void tell(Collection<UUID> players, String dungeon, Story.Chapter chapter, long from) {
		List<Story.Line> lines = chapter.lines();
		for (UUID player : players) {
			// A new chapter replaces what is left of an earlier one.
			PENDING.removeIf(p -> p.player().equals(player));
			for (int i = 0; i < lines.size(); i++) {
				PENDING.add(new Pending(player, dungeon, lines.get(i), from + (long) i * Story.LINE_GAP));
			}
		}
	}

	/** Call once per server tick. */
	public static void tick(MinecraftServer server) {
		long now = server.getTickCount();
		for (Iterator<Pending> it = PENDING.iterator(); it.hasNext(); ) {
			Pending pending = it.next();
			if (pending.due() > now) {
				continue;
			}
			it.remove();
			ServerPlayer player = server.getPlayerList().getPlayer(pending.player());
			if (player != null) {
				player.sendSystemMessage(line(Look.of(pending.dungeon()), pending.line()));
			}
		}
	}

	private static Component line(Look look, Story.Line line) {
		if (line.voice().speaker().isEmpty()) {
			return look.value(line.text()).withStyle(style -> style.withItalic(true));
		}
		return look.name(line.voice().speaker()).append(look.label(": ")).append(look.value(line.text()));
	}
}
