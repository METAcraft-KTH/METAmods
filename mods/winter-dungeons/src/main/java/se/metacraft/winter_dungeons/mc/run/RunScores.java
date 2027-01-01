package se.metacraft.winter_dungeons.mc.run;

import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.run.EndCause;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunEnd;
import se.metacraft.winter_dungeons.core.run.RunMobTag;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.core.score.Rank;
import se.metacraft.winter_dungeons.core.score.RunScore;
import se.metacraft.winter_dungeons.core.score.RunTally;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.castle.CastleGuards;
import se.metacraft.winter_dungeons.mc.jigsaw.Jigsaws;
import se.metacraft.winter_dungeons.mc.presents.Presents;
import se.metacraft.winter_dungeons.mc.stats.StatsData;
import se.metacraft.winter_dungeons.mc.util.Chat;
import se.metacraft.winter_dungeons.mc.util.Look;
import se.metacraft.winter_dungeons.mc.util.Messages;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The rank of each Run (user, 2026-12-12; rules in {@link RunScore}): counts mobs, falls, mined rails, jigsaw swaps and
 * presents while the Run is played, for the party and for each Participant. When the Run ends (not when it is
 * cancelled) every Participant gets one line with the rank and the points; its {@code [Details]} runs
 * {@code /dungeonrank}, which shows the breakdown, where hovering a line tells how it came about and what each player
 * did.
 * <p>
 * Mobs count when their Room knows of them, appeared or not: the maze's whole plan at Run start, the castle's three
 * guards. Run mobs carrying {@link #COUNTED} count as killed when they die; the Boss and what it summons don't count.
 */
public final class RunScores {
	/** On Run mobs whose death counts for the rank. */
	static final String COUNTED = "dungeons.counted";
	/** For players: shows the breakdown of their latest rank again. */
	public static final String COMMAND = "dungeonrank";
	private static final int BAR = 10;
	private static final String BAR_PIECE = "■";

	private static final Map<UUID, RunTally> ACTIVE = new HashMap<>();
	/** Each player's latest rank, for {@code /dungeonrank} (not saved). */
	private static final Map<UUID, Shown> LATEST = new HashMap<>();

	private record Shown(String dungeonName, RunScore score) {
	}

	private RunScores() {
	}

	/** At Run start, before the Rooms. */
	static void start(Run run, List<ServerPlayer> participants) {
		RunTally tally = new RunTally();
		participants.forEach(player -> tally.participant(player.getUUID(), player.getName().getString()));
		ACTIVE.put(run.id(), tally);
	}

	private static Optional<RunTally> tally(UUID runId) {
		return Optional.ofNullable(ACTIVE.get(runId));
	}

	/** Mobs that are part of the Run, whether they have appeared yet or not. */
	public static void expectMobs(UUID runId, int count) {
		tally(runId).ifPresent(tally -> tally.expectMobs(count));
	}

	/** Expected mobs that can't appear any more. */
	public static void dropMobs(UUID runId, int count) {
		tally(runId).ifPresent(tally -> tally.dropMobs(count));
	}

	/** Marks a mob, before it is spawned, as one whose death counts. */
	public static <T extends Mob> T counted(T mob) {
		mob.addTag(COUNTED);
		return mob;
	}

	/** {@code ServerLivingEntityEvents.AFTER_DEATH}: the kill goes to the player who dealt it, or got the credit. */
	public static void onDeath(LivingEntity entity, DamageSource source) {
		if (!(entity instanceof Mob mob) || !mob.entityTags().contains(COUNTED)) {
			return;
		}
		UUID killer = source.getEntity() instanceof ServerPlayer player ? player.getUUID()
				: entity.getKillCredit() instanceof ServerPlayer player ? player.getUUID() : null;
		RunMobTag.runOf(mob.entityTags()).flatMap(RunScores::tally).ifPresent(tally -> tally.mobKilled(killer));
	}

	/** A Participant fell. */
	static void fell(UUID runId, UUID player) {
		tally(runId).ifPresent(tally -> tally.fell(player));
	}

	/** A rail was broken with the Run's pickaxe. */
	public static void railMined(UUID runId, UUID player) {
		tally(runId).ifPresent(tally -> tally.railMined(player));
	}

	/** Two jigsaw tiles were swapped. */
	public static void swapped(UUID runId, UUID player) {
		tally(runId).ifPresent(tally -> tally.swapped(player));
	}

	/** The cart was sent back to its start. */
	public static void cartReset(UUID runId, UUID player) {
		tally(runId).ifPresent(tally -> tally.cartReset(player));
	}

	/** A present was picked up. */
	public static void presentFound(UUID runId, UUID player) {
		tally(runId).ifPresent(tally -> tally.presentFound(player));
	}

	/**
	 * At Run end (at the Boss' death if a loot ceremony follows: later calls give nothing), before the Rooms end (it
	 * reads them): works out the score, keeps it for {@code /dungeonrank} and counts it for the statistics board.
	 * Empty for a cancelled Run, or one that started before a restart.
	 */
	public static Optional<RunScore> finish(MinecraftServer server, Run run, RunEnd end) {
		RunTally tally = ACTIVE.remove(run.id());
		if (tally == null || end.cause() == EndCause.CANCELLED) {
			return Optional.empty();
		}
		RunRooms rooms = DungeonsServer.get().runRooms().get(run.id());
		Optional<RunScore.Rails> rails = rooms != null && rooms.has(Room.RAILS)
				? Optional.of(new RunScore.Rails(rooms.isCleared(Room.RAILS), tally.railsMined()))
				: Optional.empty();
		boolean hasJigsaws = CastleGuards.has(run.id()) || rooms != null && rooms.has(Room.BRIDGE);
		Optional<List<RunScore.Puzzle>> jigsaws = hasJigsaws
				? Optional.of(Jigsaws.puzzles(run.id()).orElse(List.of()))
				: Optional.empty();
		Optional<Presents> presents = Presents.of(run);
		int turnedIn = presents.map(Presents::turnedIn).orElse(0);
		RunScore score = RunScore.of(new RunScore.Play(run.difficulty(), end.cause(), end.elapsedTicks(),
				run.timeLimitTicks(), tally.mobsKilled(), tally.mobsExpected(), tally.deaths(), turnedIn,
				presents.map(Presents::offered).orElse(0), presents.map(Presents::carried).orElse(0), rails, jigsaws,
				tally.cartResets(), tally.players()));
		run.participants().forEach(player -> LATEST.put(player, new Shown(run.dungeonName(), score)));
		StatsData.ranked(server, run, end.cause(), end.elapsedTicks(), score, tally.names());
		DungeonsMod.LOGGER.info("Run {} of {}: rank {} ({} points; {} of {} mobs, {} deaths, {} rails mined, {} presents)",
				run.id(), run.dungeonName(), score.rank().letter(), RunScore.format(score.total()), tally.mobsKilled(),
				tally.mobsExpected(), tally.deaths(), tally.railsMined(), turnedIn);
		return Optional.of(score);
	}

	// ---- what players see ----

	/** {@code [Dungeons] Winter · Rank S+ · 312 points  [Details]} */
	public static void announce(ServerPlayer player, Look look, RunScore score) {
		MutableComponent details = Component.literal("[Details]").withStyle(style -> style
				.withColor(ChatFormatting.AQUA).withUnderlined(true)
				.withClickEvent(new ClickEvent.RunCommand("/" + COMMAND))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("See how this rank was worked out")
						.withStyle(ChatFormatting.GRAY))));
		player.sendSystemMessage(look.prefix().append(look.dungeonName()).append(dim("  ·  ")).append(look.label("Rank "))
				.append(rank(score)).append(dim("  ·  ")).append(look.value(RunScore.format(score.total())))
				.append(look.label(" points   ")).append(details));
	}

	/** {@code Your rank: S+ · 312 points}, for the action bar. */
	public static MutableComponent summary(Look look, RunScore score) {
		return look.label("Your rank: ").append(rank(score)).append(dim("  ·  "))
				.append(look.value(RunScore.format(score.total()))).append(look.label(" points"));
	}

	/** {@code /dungeonrank}: the breakdown of the player's latest rank. */
	public static int showLatest(ServerPlayer player) {
		Shown shown = LATEST.get(player.getUUID());
		if (shown == null) {
			player.sendSystemMessage(Chat.message("You have no Dungeon rank yet - finish a Run first."));
			return 0;
		}
		showDetails(player, Look.of(shown.dungeonName()), shown.score());
		return 1;
	}

	/**
	 * The breakdown: a bar and the points per category (parts indented under theirs), then the sum. Every line explains
	 * itself on hover.
	 */
	private static void showDetails(ServerPlayer player, Look look, RunScore score) {
		player.sendSystemMessage(rule(look, Component.empty().append(look.dungeonName()).append(dim("  ·  "))
				.append(look.label("Rank ")).append(rank(score))));
		List<RunScore.Line> lines = score.lines();
		for (int i = 0; i < lines.size(); i++) {
			boolean last = i + 1 == lines.size() || lines.get(i + 1).indent() == 0;
			player.sendSystemMessage(line(look, lines.get(i), last));
		}
		player.sendSystemMessage(Component.empty());
		String factor = RunScore.format(score.difficulty().scoreMultiplier());
		player.sendSystemMessage(hover(Component.literal("   ").append(look.label("Subtotal  "))
				.append(look.value(RunScore.format(score.subtotal()))).append(dim("  × " + factor + " "))
				.append(Messages.difficulty(score.difficulty())).append(dim("  =  "))
				.append(look.value(RunScore.format(score.multiplied()))), look, score.subtotalDetails()));
		player.sendSystemMessage(hover(Component.literal("   ").append(look.label("Presents  "))
				.append(look.value("+" + RunScore.format(score.presentPoints())))
				.append(dim("  (" + score.presents() + " × " + RunScore.format(RunScore.PRESENT_POINTS) + ")")),
				look, score.presentDetails()));
		if (score.cartResets() > 0) {
			player.sendSystemMessage(hover(Component.literal("   ").append(look.label("Cart resets  "))
					.append(Component.literal(RunScore.format(score.cartPoints())).withStyle(ChatFormatting.RED))
					.append(dim("  (" + score.cartResets() + " × " + RunScore.format(RunScore.CART_RESET_POINTS) + ")")),
					look, score.cartDetails()));
		}
		player.sendSystemMessage(Component.literal("   ").append(look.label("Total  "))
				.append(Component.literal(RunScore.format(score.total())).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD))
				.append(look.label(" points  →  Rank ")).append(rank(score)));
		player.sendSystemMessage(rule(look, Component.literal("Hover a line for more").withStyle(ChatFormatting.DARK_GRAY,
				ChatFormatting.ITALIC)));
	}

	/**
	 * {@code ■■■■■■■■□□  Mobs  45/50  · 18/20 killed}. A part of a category (Rails and Jigsaws under Puzzles) hangs off
	 * it on a tree branch, {@code ├─} or {@code └─} for the last, with a half-length bar and plainer text.
	 *
	 * @param last whether no further part of the same category follows
	 */
	private static MutableComponent line(Look look, RunScore.Line line, boolean last) {
		MutableComponent text = Component.literal("   ");
		if (line.indent() == 0) {
			text.append(bar(line.share(), BAR));
			text.append(look.label("  " + line.label() + "  "));
			text.append(Component.literal(RunScore.format(line.points())).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
		} else {
			text.append(Component.literal("      " + (last ? "└─ " : "├─ ")).withStyle(ChatFormatting.DARK_GRAY));
			text.append(bar(line.share(), BAR / 2));
			text.append(look.value("  " + line.label() + "  "));
			text.append(Component.literal(RunScore.format(line.points())).withStyle(ChatFormatting.WHITE));
		}
		text.append(dim("/" + RunScore.format(line.max())));
		if (!line.detail().isEmpty()) {
			text.append(dim("  ·  " + line.detail()));
		}
		return hover(text, look, line.details());
	}

	/** How well one jigsaw was solved, in lines like the breakdown's: shown over the jigsaw itself. */
	public static List<Component> puzzle(Look look, String noun, RunScore.Puzzle puzzle) {
		return List.of(
				look.label(noun + " solved!").withStyle(ChatFormatting.BOLD),
				bar(puzzle.share(), BAR),
				Component.empty().append(Component.literal(RunScore.format(puzzle.points())).withStyle(ChatFormatting.WHITE,
						ChatFormatting.BOLD)).append(dim("/" + RunScore.format(RunScore.PUZZLES_MAX) + " points")),
				dim(puzzle.taken() + (puzzle.taken() == 1 ? " move / " : " moves / ") + puzzle.allowed() + " allowed"));
	}

	/** {@code pieces} pieces, filled by the share: green from 80%, yellow from 50%, red below. */
	private static MutableComponent bar(double share, int pieces) {
		int filled = (int) Math.round(share * pieces);
		ChatFormatting colour = share >= 0.8 ? ChatFormatting.GREEN : share >= 0.5 ? ChatFormatting.YELLOW : ChatFormatting.RED;
		return Component.empty()
				.append(Component.literal(BAR_PIECE.repeat(filled)).withStyle(colour))
				.append(Component.literal(BAR_PIECE.repeat(pieces - filled)).withStyle(ChatFormatting.DARK_GRAY));
	}

	/** Hover text: headings ({@code Kills:}) in the label colour, the rest in the value colour. */
	private static MutableComponent hover(MutableComponent text, Look look, List<String> details) {
		if (details.isEmpty()) {
			return text;
		}
		MutableComponent shown = Component.empty();
		for (int i = 0; i < details.size(); i++) {
			String detail = details.get(i);
			if (i > 0) {
				shown.append("\n");
			}
			boolean heading = detail.endsWith(":") && !detail.startsWith(" ");
			shown.append(heading ? look.label(detail).withStyle(ChatFormatting.BOLD) : look.value(detail));
		}
		return text.withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(shown)));
	}

	/** {@code ━━━━━━━  title  ━━━━━━━} with struck-through spaces, as in vanilla's own chat dividers. */
	private static MutableComponent rule(Look look, Component title) {
		MutableComponent side = Component.literal("            ").withStyle(ChatFormatting.DARK_GRAY,
				ChatFormatting.STRIKETHROUGH);
		return Component.empty().append(side.copy()).append("  ").append(title).append("  ").append(side);
	}

	private static MutableComponent dim(String text) {
		return Component.literal(text).withStyle(ChatFormatting.GRAY);
	}

	private static MutableComponent rank(RunScore score) {
		return rank(score.rank());
	}

	/** The rank's letter, bold, in its colour. */
	public static MutableComponent rank(Rank rank) {
		ChatFormatting colour = switch (rank) {
			case S_PLUS -> ChatFormatting.LIGHT_PURPLE;
			case S -> ChatFormatting.GOLD;
			case A -> ChatFormatting.GREEN;
			case B -> ChatFormatting.AQUA;
			case C -> ChatFormatting.YELLOW;
			case D -> ChatFormatting.RED;
		};
		return Component.literal(rank.letter()).withStyle(colour, ChatFormatting.BOLD);
	}
}
