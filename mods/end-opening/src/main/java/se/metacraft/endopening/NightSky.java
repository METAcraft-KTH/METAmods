package se.metacraft.endopening;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.clock.ClockNetworkState;
import net.minecraft.world.clock.WorldClock;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;

/**
 * Night on the screens of players near the site, while the server's own clock runs on as normal: the day counter, mob
 * spawning, sleeping and everything else in the world go by the real time. Each player is sent their own state of the
 * overworld clock, aimed at a time between the real one and a midnight, by how close they are to the frame: the sun
 * sets as they walk in and comes back as they walk out. Every half second the clock is sent running at whatever rate gets
 * it to where it should be by the next update, so their game moves it smoothly in between, forwards or backwards. Once a
 * player's sky is back at the real time, they are sent the real state. The server only sends clock states when a clock is
 * changed, so nothing of vanilla's undoes this in between; anything that does is put right at the next update.
 */
final class NightSky {

	private static final long DAY = 24000;
	private static final long MIDNIGHT = 18000;
	private static final int UPDATE = 10;
	/** Fastest a sky is moved, in clock ticks per tick: from noon to midnight in about seven seconds. */
	private static final float MAX_RATE = 90;

	/**
	 * A player's sky: at {@code from} at tick {@code start}, moving at {@code rate}, aimed at the midnight {@code midnight}
	 * picked when it started to change.
	 */
	private record Sky(long from, long start, float rate, long midnight) {
		long at(long now) {
			return from + Math.round(rate * (now - start));
		}
	}

	private final Map<UUID, Sky> skies = new HashMap<>();

	/** {@code night} is how much night the event calls for at the moment, 0 to 1. */
	void tick(MinecraftServer server, long now, @Nullable BlockPos portal, float night) {
		if (now % UPDATE != 0) return;
		var level = server.overworld();
		var clock = level.dimensionType().defaultClock().orElse(null);
		if (clock == null) return;
		long real = server.clockManager().getInstance(clock).totalTicks();
		var online = new HashSet<UUID>();
		for (var player : server.getPlayerList().getPlayers()) {
			online.add(player.getUUID());
			float amount = 0;
			if (night > 0 && portal != null && player.level() == level) {
				amount = night * Nearness.of(player, portal);
			}
			var sky = skies.get(player.getUUID());
			if (sky == null) {
				if (amount <= 0) continue;
				sky = new Sky(real, now, 1, nearestMidnight(real));
			}
			long shown = sky.at(now);
			if (amount <= 0 && Math.abs(shown - real) <= MAX_RATE) {
				skies.remove(player.getUUID());
				player.connection.send(server.clockManager().createFullSyncPacket());
				continue;
			}
			long next = real + UPDATE;
			long target = next + Math.round(amount * (sky.midnight - next));
			float rate = Math.clamp((target - shown) / (float) UPDATE, -MAX_RATE, MAX_RATE);
			skies.put(player.getUUID(), new Sky(shown, now, rate, sky.midnight));
			send(player, clock, shown, rate, level.getGameTime());
		}
		skies.keySet().removeIf(id -> !online.contains(id));
	}

	/** The midnight nearest a time, before or after it. */
	private static long nearestMidnight(long ticks) {
		long dayTime = Math.floorMod(ticks, DAY);
		return ticks + Math.floorMod(MIDNIGHT - dayTime + DAY / 2, DAY) - DAY / 2;
	}

	private static void send(ServerPlayer player, Holder<WorldClock> clock, long ticks, float rate, long gameTime) {
		player.connection.send(new ClientboundSetTimePacket(gameTime, Map.of(clock, new ClockNetworkState(ticks, 0, rate))));
	}
}
