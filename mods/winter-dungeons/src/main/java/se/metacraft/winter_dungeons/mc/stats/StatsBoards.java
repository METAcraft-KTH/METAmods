package se.metacraft.winter_dungeons.mc.stats;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.ChunkAttachment;
import eu.pb4.polymer.virtualentity.api.elements.InteractionElement;
import eu.pb4.polymer.virtualentity.api.elements.TextDisplayElement;
import eu.pb4.polymer.virtualentity.api.elements.VirtualElement;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.Vec3;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.score.Rank;
import se.metacraft.winter_dungeons.core.score.RunScore;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.core.stats.DungeonStats;
import se.metacraft.winter_dungeons.core.util.Clock;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.RunScores;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import se.metacraft.winter_dungeons.mc.util.Look;
import se.metacraft.winter_dungeons.mc.util.Messages;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Each Dungeon's statistics board (user, 2026-12-22): floating text that an admin puts up, showing either the all-time
 * statistics (Victories, losses, Victories per rank) or the ten best Runs (Difficulty, score and rank, time and the
 * heads of the party). A left or right click anywhere on it turns to the other page, for everybody. It is a Polymer
 * hologram, never saved with the world: it is put up again wherever its chunk is loaded, from what {@link StatsData}
 * remembers.
 */
public final class StatsBoards {
	private static final int REFRESH_TICKS = 20;
	private static final int LINE_WIDTH = 400;
	private static final float VIEW_RANGE = 1.5f;
	/** The clickable part: this many blocks wide (one click box per block) and high, from the board's foot. */
	private static final int CLICK_WIDTH = 7;
	private static final float CLICK_HEIGHT = 4;
	/** One click turns one page, not two when a click is also sent for the other hand. */
	private static final int CLICK_PAUSE_TICKS = 4;
	private static final Map<String, Shown> SHOWN = new HashMap<>();
	/** The boards showing the Top 10 now; the others show the statistics. Not saved. */
	private static final Set<String> TOP = new HashSet<>();
	private static final Map<String, Integer> LAST_CLICK = new HashMap<>();

	private record Shown(Point at, ElementHolder holder, TextDisplayElement text) {
	}

	private StatsBoards() {
	}

	/** Call once per server tick. */
	public static void tick(MinecraftServer server) {
		DungeonsServer state = DungeonsServer.current();
		if (state == null || server.getTickCount() % REFRESH_TICKS != 0) {
			return;
		}
		Map<String, Point> boards = StatsData.get(server).boards();
		for (String key : List.copyOf(SHOWN.keySet())) {
			if (!boards.containsKey(key) || state.dungeons().get(key).isEmpty()) {
				SHOWN.remove(key).holder().destroy();
			}
		}
		boards.forEach((key, at) -> text(server, key).ifPresent(text -> show(server, key, at, text)));
	}

	/** The page the board is on, or empty if its Dungeon is gone. */
	private static Optional<Component> text(MinecraftServer server, String key) {
		return DungeonsServer.get().dungeons().get(key).map(dungeon -> {
			Look look = Look.of(dungeon);
			DungeonStats stats = StatsData.get(server).stats(key);
			return TOP.contains(key) ? topRuns(look, stats) : statistics(look, stats);
		});
	}

	/** A left or right click on the board: the other page, at once. */
	private static void clicked(ServerPlayer player, String key) {
		MinecraftServer server = player.level().getServer();
		Integer last = LAST_CLICK.get(key);
		if (last != null && server.getTickCount() - last < CLICK_PAUSE_TICKS) {
			return;
		}
		LAST_CLICK.put(key, server.getTickCount());
		if (!TOP.remove(key)) {
			TOP.add(key);
		}
		Shown shown = SHOWN.get(key);
		if (shown != null) {
			text(server, key).ifPresent(shown.text()::setText);
		}
		Sounds.play(player, SoundMoment.BOARD_OPEN);
	}

	/** {@code /dungeon <name> statsboard}: at the admin's feet, facing them. Returns where it stood before. */
	public static Optional<Point> place(ServerPlayer admin, String dungeonName) {
		Point at = new Point(RunController.dimensionOf(admin.level()), admin.getBlockX() + 0.5, admin.getY(),
				admin.getBlockZ() + 0.5, admin.getDirection().getOpposite().toYRot(), 0f);
		Optional<Point> old = StatsData.get(admin.level().getServer()).placeBoard(dungeonName, at);
		hide(dungeonName);
		return old;
	}

	/** {@code /dungeon <name> statsboard remove}, and when the Dungeon is deleted. */
	public static Optional<Point> remove(MinecraftServer server, String dungeonName) {
		hide(dungeonName);
		return StatsData.get(server).removeBoard(dungeonName);
	}

	private static void hide(String dungeonName) {
		Optional.ofNullable(SHOWN.remove(StatsData.key(dungeonName))).ifPresent(shown -> shown.holder().destroy());
	}

	private static void show(MinecraftServer server, String key, Point at, Component text) {
		ServerLevel level = RunController.level(server, at.dimension());
		if (level == null || !level.isLoaded(BlockPos.containing(at.x(), at.y(), at.z()))) {
			return;
		}
		Shown shown = SHOWN.get(key);
		// Gone with its chunk, or moved.
		if (shown == null || shown.holder().getAttachment() == null || !shown.at().equals(at)) {
			if (shown != null) {
				shown.holder().destroy();
			}
			ElementHolder holder = new ElementHolder();
			TextDisplayElement element = holder.addElement(new TextDisplayElement());
			element.setYaw(at.yaw());
			element.setLineWidth(LINE_WIDTH);
			element.setViewRange(VIEW_RANGE);
			element.setShadow(true);
			addClickBoxes(holder, key, at.yaw());
			ChunkAttachment.ofTicking(holder, level, new Vec3(at.x(), at.y(), at.z()));
			shown = new Shown(at, holder, element);
			SHOWN.put(key, shown);
		}
		if (!text.equals(shown.text().getText())) {
			shown.text().setText(text);
		}
	}

	/** Invisible interaction boxes side by side along the board's face; they don't block anybody. */
	private static void addClickBoxes(ElementHolder holder, String key, float yaw) {
		VirtualElement.InteractionHandler handler = new VirtualElement.InteractionHandler() {
			@Override
			public void interact(ServerPlayer player, InteractionHand hand, Vec3 at, boolean secondary) {
				clicked(player, key);
			}

			@Override
			public void attack(ServerPlayer player) {
				clicked(player, key);
			}
		};
		double rad = Math.toRadians(yaw);
		for (int i = 0; i < CLICK_WIDTH; i++) {
			double along = i - (CLICK_WIDTH - 1) / 2.0;
			InteractionElement box = holder.addElement(new InteractionElement(handler));
			box.setSize(1, CLICK_HEIGHT);
			box.setResponse(true);
			box.setOffset(new Vec3(Math.cos(rad) * along, 0, Math.sin(rad) * along));
		}
	}

	// ---- the pages ----

	/** Victories, losses and Victories per rank, best rank first. */
	private static Component statistics(Look look, DungeonStats stats) {
		MutableComponent text = title(look, "All-Time Statistics");
		text.append("\n\n").append(look.label("Completed  ")).append(look.value(String.valueOf(stats.completed())));
		text.append("\n").append(look.label("Lost  ")).append(look.value(String.valueOf(stats.lost())));
		text.append("\n\n").append(look.label("Victories by grade"));
		List<Rank> ranks = List.of(Rank.values()).reversed();
		for (Rank rank : ranks) {
			text.append("\n").append(RunScores.rank(rank)).append(dim("  ·  "))
					.append(look.value(String.valueOf(stats.grade(rank))));
		}
		return text.append("\n\n").append(pages(false));
	}

	/** {@code 1. Hard · 312.5 S+ · 12:34 · (heads)}, an empty row for each place not taken yet. */
	private static Component topRuns(Look look, DungeonStats stats) {
		MutableComponent text = title(look, "Top " + DungeonStats.TOP + " Runs");
		text.append("\n");
		for (int place = 0; place < DungeonStats.TOP; place++) {
			text.append("\n").append(look.label((place + 1) + ". "));
			if (place >= stats.best().size()) {
				text.append(dim("—"));
				continue;
			}
			DungeonStats.BestRun run = stats.best().get(place);
			text.append(Messages.difficulty(run.difficulty())).append(dim("  ·  "))
					.append(look.value(RunScore.format(run.score()) + " ")).append(RunScores.rank(run.rank()))
					.append(dim("  ·  ")).append(look.value(Clock.format(run.ticks()))).append(dim("  ·  "));
			for (DungeonStats.RunPlayer player : run.players()) {
				text.append(Component.object(new PlayerSprite(ResolvableProfile.createUnresolved(player.id()), true),
						Component.literal("[" + player.name() + "]")));
			}
		}
		return text.append("\n\n").append(pages(true));
	}

	private static MutableComponent title(Look look, String what) {
		return Component.empty().append(look.dungeonName().withStyle(ChatFormatting.BOLD)).append("\n")
				.append(look.label(what).withStyle(ChatFormatting.BOLD));
	}

	/** {@code ● ○}: which of the two pages this is. */
	private static MutableComponent pages(boolean top) {
		return Component.empty().append(Component.literal("●").withStyle(top ? ChatFormatting.DARK_GRAY : ChatFormatting.WHITE))
				.append(" ").append(Component.literal("●").withStyle(top ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY));
	}

	private static MutableComponent dim(String text) {
		return Component.literal(text).withStyle(ChatFormatting.GRAY);
	}
}
