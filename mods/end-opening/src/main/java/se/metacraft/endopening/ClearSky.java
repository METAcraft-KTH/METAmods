package se.metacraft.endopening;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * No rain on the screens of players near the site, as {@link NightSky} does night: the server's own weather runs on as
 * normal, and each player near enough is sent a rain and thunder level lowered by how close they are and how much of the event
 * is on. The game only sends the levels as they change, so while it rains they are put right every half second. Once a
 * player is out of reach, or the event is over, they are sent the real levels.
 */
final class ClearSky {

	private static final int UPDATE = 10;

	private final Set<UUID> held = new HashSet<>();

	/** {@code night} is how much of the event's sky is on at the moment, 0 to 1. */
	void tick(MinecraftServer server, long now, @Nullable BlockPos portal, float night) {
		if (now % UPDATE != 0) return;
		var level = server.overworld();
		float rain = level.getRainLevel(1f), thunder = level.getThunderLevel(1f);
		var online = new HashSet<UUID>();
		for (var player : server.getPlayerList().getPlayers()) {
			online.add(player.getUUID());
			float hold = 0;
			if (night > 0 && portal != null && player.level() == level) {
				hold = night * Nearness.of(player, portal);
			}
			boolean was = held.contains(player.getUUID());
			if (hold > 0 && (rain > 0 || thunder > 0)) {
				held.add(player.getUUID());
				send(player, rain * (1 - hold), thunder * (1 - hold));
			} else if (was) {
				held.remove(player.getUUID());
				send(player, rain, thunder);
			}
		}
		held.retainAll(online);
	}

	private static void send(ServerPlayer player, float rain, float thunder) {
		player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, rain));
		player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, thunder));
	}
}
