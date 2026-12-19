package se.metacraft.endopening;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Predicate;

/**
 * Everything the event says: its chat messages, marked with a violet star; lines on the action bar, which unlike titles
 * leave the view clear; and the boss bar, framed by the pack.
 */
final class Herald {

	private static final int STAR = 0x9B6BFF, VIOLET = 0xC9A6FF, TEAL = 0x7FE0C8;

	private final MinecraftServer server;
	private @Nullable ServerBossEvent bar;

	Herald(MinecraftServer server) {
		this.server = server;
	}

	void started(long ticks) {
		broadcast(Component.literal("The End opens in ").withColor(VIOLET)
				.append(Component.literal(formatTime(ticks)).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD))
				.append(Component.literal(". Follow the eye on your locator bar to the stronghold.").withColor(VIOLET)));
	}

	void rescheduled(long ticks) {
		broadcast(Component.literal("The End now opens in ").withColor(VIOLET)
				.append(Component.literal(formatTime(ticks)).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD))
				.append(Component.literal(".").withColor(VIOLET)));
	}

	void countdown(long left, float progress) {
		showBar("The End opens in " + formatTime(left), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS, progress);
	}

	/** How many are gathered, on the action bar of those near the site; it stays up while this is sent every 10 ticks. */
	void gathered(BlockPos portal, int count) {
		var line = Component.literal(count + "/" + server.getPlayerList().getPlayerCount() + " at the portal").withStyle(ChatFormatting.LIGHT_PURPLE);
		for (var player : server.overworld().players()) {
			if (Nearness.of(player, portal) > 0) player.sendSystemMessage(line, true);
		}
	}

	void timeUp() {
		actionBar(Component.literal("Time's up! The eyes descend").withStyle(ChatFormatting.GREEN));
		lighting(0);
	}

	/** The bar while the eyes go in, a notch for each. */
	void lighting(int landed) {
		showBar("Lighting the portal", BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_12, (float) landed / PortalFrame.SLOTS);
	}

	/** The End is open, with a way to join for those {@code mayJoin} lets, who are elsewhere. */
	void lit(Predicate<ServerPlayer> mayJoin) {
		hideBar();
		actionBar(Component.literal("The End is open").withStyle(ChatFormatting.LIGHT_PURPLE));
		var message = Component.literal("The End is open!").withColor(VIOLET).withStyle(ChatFormatting.BOLD)
				.append(Component.literal(" Step through the portal.").withColor(VIOLET).withStyle(style -> style.withBold(false)));
		var withJoin = message.copy()
				.append(Component.literal(" Too far away? ").withStyle(style -> style.withBold(false).withColor(ChatFormatting.GRAY)))
				.append(Component.literal("[Join]").withColor(TEAL).withStyle(style -> style.withBold(false)
						.withClickEvent(new ClickEvent.RunCommand("/end-opening join"))
						.withHoverEvent(new HoverEvent.ShowText(Component.literal("Teleport to the rim of the shaft")))));
		for (var player : server.getPlayerList().getPlayers()) {
			player.sendSystemMessage(marked(mayJoin.test(player) ? withJoin : message));
		}
		server.sendSystemMessage(marked(message));
	}

	void dragonFallen() {
		broadcast(Component.literal("The ").withColor(VIOLET)
				.append(Component.literal("Ender Dragon").withColor(TEAL).withStyle(ChatFormatting.BOLD))
				.append(Component.literal(" has fallen. The End Opening is over.").withColor(VIOLET)));
	}

	void hideBar() {
		if (bar != null) {
			bar.removeAllPlayers();
			bar = null;
		}
	}

	private void showBar(String text, BossEvent.BossBarColor color, BossEvent.BossBarOverlay overlay, float progress) {
		var name = BarTitle.of(text);
		if (bar == null) {
			bar = new ServerBossEvent(UUID.randomUUID(), name, color, overlay);
		}
		bar.setName(name);
		bar.setColor(color);
		bar.setOverlay(overlay);
		bar.setProgress(Math.clamp(progress, 0f, 1f));
		var online = server.getPlayerList().getPlayers();
		online.forEach(bar::addPlayer);
		bar.getPlayers().stream().filter(player -> !online.contains(player)).toList().forEach(bar::removePlayer);
	}

	private void actionBar(Component line) {
		for (var player : server.getPlayerList().getPlayers()) {
			player.sendSystemMessage(line, true);
		}
	}

	private void broadcast(Component message) {
		server.getPlayerList().broadcastSystemMessage(marked(message), false);
	}

	/** After a violet star, which marks the event's messages. */
	private static Component marked(Component message) {
		return Component.literal("✦ ").withColor(STAR).append(message);
	}

	static String formatTime(long ticks) {
		long seconds = (ticks + 19) / 20;
		return seconds / 60 + ":" + String.format("%02d", seconds % 60);
	}
}
