package se.metacraft.winter_dungeons.mc.run;

import se.metacraft.winter_dungeons.core.run.ParticipantState;
import se.metacraft.winter_dungeons.core.run.ParticipantStatus;
import se.metacraft.winter_dungeons.core.run.Party;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.mc.util.Look;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Reads a Run's Participants from the game. The single place that turns players into
 * {@link ParticipantStatus}; "living" itself is defined by {@link ParticipantStatus#living()}.
 */
public final class Participants {
	private Participants() {
	}

	/** Each Participant's status right now, in Run order. */
	static Party party(MinecraftServer server, Run run) {
		return new Party(run.participants().stream().map(id -> status(server, run, id)).toList());
	}

	public static ParticipantStatus status(MinecraftServer server, Run run, UUID id) {
		ServerPlayer player = server.getPlayerList().getPlayer(id);
		if (player == null) {
			return ParticipantStatus.offline(id);
		}
		ParticipantState saved = player.getAttached(RunController.PARTICIPANT);
		// Run data missing or from another Run: not playing this Run, so never living in it.
		// Game mode doesn't matter: an admin's /gamemode doesn't make a Participant fall.
		boolean fallen = saved == null || !saved.runId().equals(run.id()) || saved.fallen();
		return new ParticipantStatus(id, true, fallen);
	}

	/** Online Participants of this Run, living or fallen, in Run order. */
	public static List<ServerPlayer> online(MinecraftServer server, Run run) {
		return players(server, run.participants());
	}

	/** Everybody who should see and hear the Run: its online Participants and the {@link Visitors} watching them. */
	public static List<ServerPlayer> audience(MinecraftServer server, Run run) {
		return Stream.concat(online(server, run).stream(), Visitors.of(server, run).stream()).toList();
	}

	/** Living Participants (online, not fallen), in Run order. */
	public static List<ServerPlayer> living(MinecraftServer server, Run run) {
		// Asked many times a tick.
		List<ServerPlayer> living = new ArrayList<>();
		for (UUID id : run.participants()) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null && status(server, run, id).living()) {
				living.add(player);
			}
		}
		return living;
	}

	/** {@code [Dungeons] <text>} to every online Participant. Chat, as the Run's timer overwrites action bar texts. */
	public static void tell(MinecraftServer server, Run run, String text) {
		Look look = Look.of(run.dungeonName());
		online(server, run).forEach(player -> player.sendSystemMessage(look.message(text)));
	}

	/** The online player with this id. */
	public static Optional<ServerPlayer> player(MinecraftServer server, UUID id) {
		return Optional.ofNullable(server.getPlayerList().getPlayer(id));
	}

	/** The online players among these ids, in the same order. */
	static List<ServerPlayer> players(MinecraftServer server, List<UUID> ids) {
		return ids.stream().map(id -> server.getPlayerList().getPlayer(id)).filter(Objects::nonNull).toList();
	}
}
