package se.metacraft.winter_dungeons.mc.run;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import org.jetbrains.annotations.Nullable;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.util.Clock;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.util.Messages;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** A snowflake and the time left behind the name of everybody who is in a Run, in the tab list (SPEC.md section 25). */
public final class TabTimers {
	private static final int REFRESH_TICKS = Clock.ticks(1);

	private TabTimers() {
	}

	/**
	 * The name for the tab list, or {@code displayName} as it is for whoever isn't in a Run.
	 *
	 * @param displayName what the entry would show; {@code null} for the plain profile name in the team's colours
	 */
	public static @Nullable Component name(ServerPlayer player, String profileName, @Nullable Component displayName) {
		DungeonsServer state = DungeonsServer.current();
		Optional<Run> run = state == null ? Optional.empty() : state.runs().runOf(player.getUUID());
		if (run.isEmpty()) {
			return displayName;
		}
		Component name = displayName != null ? displayName
				: PlayerTeam.formatNameForTeam(player.getTeam(), Component.literal(profileName));
		return Messages.tabName(name, RunController.timeLeft(run.get(), player.level().getServer()));
	}

	/** Once a second: the names of everybody in a Run, and of those who have just come out. */
	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % REFRESH_TICKS != 0) {
			return;
		}
		DungeonsServer state = DungeonsServer.get();
		Set<UUID> inRun = new HashSet<>();
		state.runs().all().forEach(run -> inRun.addAll(run.participants()));
		Set<UUID> changed = new HashSet<>(state.tabTimers());
		changed.addAll(inRun);
		state.tabTimers().clear();
		state.tabTimers().addAll(inRun);
		List<ServerPlayer> players = Participants.players(server, List.copyOf(changed));
		if (!players.isEmpty()) {
			server.getPlayerList().broadcastAll(new ClientboundPlayerInfoUpdatePacket(
					EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME), players));
		}
	}
}
