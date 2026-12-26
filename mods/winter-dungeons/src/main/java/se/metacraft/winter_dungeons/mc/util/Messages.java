package se.metacraft.winter_dungeons.mc.util;

import se.metacraft.winter_dungeons.core.board.DifficultyBoard;
import se.metacraft.winter_dungeons.core.board.DifficultyChange;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.queue.QueueStatus;
import se.metacraft.winter_dungeons.core.util.Clock;
import se.metacraft.winter_dungeons.mc.board.DifficultyLook;
import se.metacraft.winter_dungeons.mc.boss.KrampusBoss;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Player-facing action bar and title texts (SPEC.md section 9) in the Dungeon's {@link Look} (section 13).
 * Difficulty names keep their own colours, as do the red end titles and the red/bold last minute.
 */
public final class Messages {
	private static final long LAST_MINUTE = Clock.ticks(60);

	private Messages() {
	}

	public static MutableComponent difficulty(Difficulty difficulty) {
		return Component.literal(difficulty.displayName()).withStyle(DifficultyLook.of(difficulty).colour());
	}

	/** {@code Winter (Normal) – starting in 23s · 3 players}, or {@code Winter – starting in 3} at the end. */
	public static Component countdown(Look look, Difficulty difficulty, QueueStatus status) {
		if (status.finalSeconds()) {
			return look.dungeonName().append(look.value(" – starting in " + status.secondsLeft()));
		}
		int players = status.counted().size();
		return look.dungeonName()
				.append(look.value(" (")).append(difficulty(difficulty)).append(look.value(")"))
				.append(look.value(" – starting in " + status.secondsLeft() + "s"))
				.append(look.label(" · " + players + (players == 1 ? " player" : " players")));
	}

	/** {@code Alex set difficulty to Hard – countdown restarted} */
	public static Component difficultyChanged(Look look, DifficultyChange change) {
		return look.value(change.playerName()).append(look.label(" set difficulty to "))
				.append(difficulty(change.difficulty())).append(look.label(" – countdown restarted"));
	}

	/** Why a player can't use the Difficulty Board, e.g. {@code Stand in the Queue Zone to choose a difficulty}. */
	public static Component boardRefusal(Look look, DifficultyBoard.Refusal refusal) {
		return switch (refusal) {
			case CLOSED -> closed(look);
			case LOCKED -> look.dungeonName().append(look.value(" in progress – "))
					.append(look.label("choose difficulty when it ends"));
			case OUTSIDE_ZONE -> look.label(refusal.text(look.dungeon()));
		};
	}

	/** {@code Winter's Difficulty Board}, told to a non-op who tries to break it. */
	public static Component boardOwner(Look look) {
		return look.dungeonName().append(look.label("'s Difficulty Board"));
	}

	/** {@code Winter is closed} */
	public static Component closed(Look look) {
		return look.dungeonName().append(look.value(" is closed"));
	}

	/** The countdown is over, but the Rooms aren't ready yet. */
	public static Component preparing(Look look) {
		return look.label("Preparing the dungeon…");
	}

	/** {@code Winter in progress – 4:12 left}, with {@code · right-click the board to spectate} if that is allowed. */
	public static Component inProgress(Look look, long remainingTicks, boolean spectators) {
		return look.dungeonName().append(look.value(" in progress – " + Clock.format(remainingTicks) + " left"))
				.append(look.label(spectators ? " · right-click the board to spectate" : ""));
	}

	/** {@code Winter in progress – this party plays without spectators} */
	public static Component noSpectators(Look look) {
		return look.dungeonName().append(look.value(" in progress – "))
				.append(look.label("this party plays without spectators"));
	}

	/** Chat to the zone: {@code Alex turned spectating off}. */
	public static Component spectatorsChanged(Look look, String player, boolean allowed) {
		return look.prefix().append(look.value(player)).append(look.label(" turned spectating "))
				.append(onOff(allowed));
	}

	/** {@code on} in green or {@code off} in red. */
	public static MutableComponent onOff(boolean on) {
		return Component.literal(on ? "on" : "off").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED);
	}

	/** For the carrier: {@code Remove restricted items: Ender Pearl, Elytra} (label colour, item names value colour). */
	public static Component restrictedItems(Look look, List<Component> itemNames) {
		MutableComponent message = Component.empty().append(look.label("Remove restricted items: "));
		for (int i = 0; i < itemNames.size(); i++) {
			if (i > 0) {
				message.append(look.label(", "));
			}
			message.append(look.value(itemNames.get(i)));
		}
		return message;
	}

	/** For everyone else: {@code Waiting: Alex has restricted items} (or {@code Alex and Sam have}). */
	public static Component waiting(Look look, List<String> blockers) {
		String names = blockers.size() <= 1 ? String.join("", blockers)
				: String.join(", ", blockers.subList(0, blockers.size() - 1)) + " and " + blockers.getLast();
		return look.label("Waiting: ").append(look.value(names))
				.append(look.label(blockers.size() <= 1 ? " has restricted items" : " have restricted items"));
	}

	/** {@code You just played Winter - you can play again in 14:32} */
	public static Component coolingDown(Look look, long ticksLeft) {
		return look.label("You just played ").append(look.dungeonName()).append(look.label(" - you can play again in "))
				.append(look.value(Clock.format(ticksLeft)));
	}

	/** {@code Winter is full (6/6)} */
	public static Component full(Look look, int max) {
		return look.dungeonName().append(look.value(" is full (" + max + "/" + max + ")"));
	}

	/**
	 * Only {@code 8:42 left · Presents 5 · Ornaments 3/9} (user, 2026-12-11): the presents if the Run has any, the
	 * ornaments while in the maze; the time turns red and bold in the last minute.
	 */
	public static Component runTimer(Look look, Difficulty difficulty, long remainingTicks, Optional<String> ornaments,
			Optional<String> presents) {
		MutableComponent timer = Component.empty().append(timeLeft(look, remainingTicks));
		presents.ifPresent(text -> timer.append(look.label(" · ")).append(look.value(text)));
		ornaments.ifPresent(text -> timer.append(look.label(" · ")).append(look.value(text)));
		return timer;
	}

	/**
	 * {@code Krampus is invulnerable – kill his minions! (3 left) · 8:42 left}; without minions yet
	 * {@code Krampus is invulnerable – his minions are coming! · 8:42 left}.
	 */
	public static Component bossGuarded(Look look, int minions, long remainingTicks) {
		return Component.literal(KrampusBoss.NAME + " is invulnerable – ")
				.withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
				.append(Component.literal(minions > 0 ? "kill his minions! (" + minions + " left)"
						: "his minions are coming!").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
				.append(Component.literal(" · ").withStyle(ChatFormatting.GRAY).withStyle(s -> s.withBold(false)))
				.append(timeLeft(look, remainingTicks).withStyle(s -> s.withBold(remainingTicks <= LAST_MINUTE)));
	}

	/**
	 * {@code Spectating Sam · ❤ 14/20 +4 · respawn in 0:25 · 5:10 left}: spectators don't see the
	 * target's own hearts (user, 2026-12-13). The {@code +4} is absorption.
	 */
	public static Component spectating(Look look, ServerPlayer target, long respawnTicks, long remainingTicks) {
		return watched(look, target).append(look.label(" · respawn in "))
				.append(look.value(Clock.format(respawnTicks))).append(look.label(" · "))
				.append(timeLeft(look, remainingTicks));
	}

	/** {@code Spectating Sam · ❤ 14/20 · 5:10 left · sneak to leave}, for somebody who isn't in the Run. */
	public static Component visiting(Look look, ServerPlayer target, OptionalLong remainingTicks) {
		MutableComponent text = watched(look, target);
		remainingTicks.ifPresent(ticks -> text.append(look.label(" · ")).append(timeLeft(look, ticks)));
		return text.append(look.label(" · sneak to leave"));
	}

	/** In the tab list: {@code Sam ❄ 5:10}; the time is red in the last minute and left out once the Run is won. */
	public static Component tabName(Component name, OptionalLong remainingTicks) {
		MutableComponent text = Component.empty().append(name)
				.append(Component.literal(" ❄").withStyle(ChatFormatting.AQUA));
		remainingTicks.ifPresent(ticks -> text.append(Component.literal(" " + Clock.format(ticks))
				.withStyle(ticks <= LAST_MINUTE ? ChatFormatting.RED : ChatFormatting.GRAY)));
		return text;
	}

	/** {@code Spectating Sam · ❤ 14/20 +4} */
	private static MutableComponent watched(Look look, ServerPlayer target) {
		int health = (int) Math.ceil(target.getHealth());
		int most = (int) Math.ceil(target.getMaxHealth());
		int extra = (int) Math.ceil(target.getAbsorptionAmount());
		MutableComponent text = look.label("Spectating ").append(look.value(target.getName().getString()))
				.append(look.label(" · "))
				.append(Component.literal("❤ " + health + "/" + most).withStyle(ChatFormatting.RED));
		if (extra > 0) {
			text.append(Component.literal(" +" + extra).withStyle(ChatFormatting.GOLD));
		}
		return text;
	}

	/** Chat to the Run: {@code Sam respawned}. */
	public static Component respawned(Look look, String player) {
		return look.value(player).append(look.label(" respawned"));
	}

	/** {@code 8:42 left}, red and bold in the last minute in every scheme. */
	private static MutableComponent timeLeft(Look look, long remainingTicks) {
		String time = Clock.format(remainingTicks) + " left";
		return remainingTicks <= LAST_MINUTE
				? Component.literal(time).withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
				: look.value(time);
	}

	/** Title {@code Winter} / {@code Normal · 15:00}. */
	public static void runStartTitle(ServerPlayer player, Look look, Difficulty difficulty, long timeLimitTicks) {
		title(player, look.dungeonName(),
				difficulty(difficulty).append(look.value(" · " + Clock.format(timeLimitTicks))));
	}

	/** Title {@code Time's up} / {@code Winter on Normal}. */
	public static void timeUpTitle(ServerPlayer player, Look look, Difficulty difficulty) {
		title(player, Component.literal("Time's up").withStyle(ChatFormatting.RED),
				look.dungeonName().append(look.value(" on ")).append(difficulty(difficulty)));
	}

	/** Title {@code Defeated} / {@code Winter on Hard}. */
	public static void defeatedTitle(ServerPlayer player, Look look, Difficulty difficulty) {
		title(player, Component.literal("Defeated").withStyle(ChatFormatting.RED),
				look.dungeonName().append(look.value(" on ")).append(difficulty(difficulty)));
	}

	/** Title {@code Victory!} (name colour) / {@code Winter cleared on Hard in 6:18}. */
	public static void victoryTitle(ServerPlayer player, Look look, Difficulty difficulty, long elapsedTicks) {
		title(player, look.name("Victory!"),
				look.dungeonName().append(look.value(" cleared on ")).append(difficulty(difficulty))
						.append(look.value(" in " + Clock.format(elapsedTicks))));
	}

	/** Everybody at the loot ceremony sees it when somebody's chest holds a custom item (user, 2026-12-16). */
	public static void mythicTitle(ServerPlayer player, String finder, Component item) {
		title(player, Component.literal("✦ MYTHIC ✦").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD),
				Component.literal(finder + " found ").withStyle(ChatFormatting.GRAY).append(item));
	}

	/** Who made the Snowy Valley: chat after a Victory there (user, 2026-12-13). */
	public static List<Component> credits(Look look) {
		return List.of(Component.empty(),
				Component.literal("  ").append(look.name("Thank you for playing!")),
				Component.literal("  ").append(look.label("Design by ")).append(look.value("ImAlno")),
				Component.literal("  ").append(look.label("Map builders ")).append(look.value("Marqsande"))
						.append(look.label(" & ")).append(look.value("TheFlyingDog42")),
				Component.empty());
	}

	static void title(ServerPlayer player, Component title, Component subtitle) {
		player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
		player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
		player.connection.send(new ClientboundSetTitleTextPacket(title));
	}
}
