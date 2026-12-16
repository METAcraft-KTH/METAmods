package se.metacraft.winter_dungeons.mc.valley;

import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * The sky is always clear in the Dungeon's own dimension (user, 2026-12-12: no snow falling; it snowed there before).
 * The dimension shares the overworld's weather, so players there are told it is clear whatever the overworld's is, and
 * no snow settles ({@code ServerLevelMixin}). Told again now and then, since the server tells players there when the
 * overworld's weather changes.
 */
public final class ValleyWeather {
	private static final int AGAIN_TICKS = 40;
	private static final Set<UUID> CLEARED = new HashSet<>();

	private ValleyWeather() {
	}

	/** Call once per server tick. */
	public static void tick(MinecraftServer server) {
		boolean again = server.getTickCount() % AGAIN_TICKS == 0;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			boolean inValley = ValleyMap.isValley(player.level());
			boolean cleared = CLEARED.contains(player.getUUID());
			if (inValley && (!cleared || again)) {
				player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.STOP_RAINING, 0f));
				player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, 0f));
				player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, 0f));
				CLEARED.add(player.getUUID());
			} else if (!inValley && cleared) {
				CLEARED.remove(player.getUUID());
				tellRealWeather(player);
			}
		}
		CLEARED.removeIf(id -> server.getPlayerList().getPlayer(id) == null);
	}

	/** The weather where the player is now. */
	private static void tellRealWeather(ServerPlayer player) {
		ServerLevel level = player.level();
		if (level.isRaining()) {
			player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.START_RAINING, 0f));
		} else {
			player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.STOP_RAINING, 0f));
		}
		player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE,
				level.getRainLevel(1f)));
		player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE,
				level.getThunderLevel(1f)));
	}
}
