package se.metacraft.winter_dungeons.mc.queue;

import se.metacraft.winter_dungeons.core.dungeon.ValleyLayout;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.queue.EntranceGate;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.boss.ArenaEntrance;
import se.metacraft.winter_dungeons.mc.run.Participants;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.util.Look;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The party goes into each new part of the Snowy Valley together the first time (user, 2026-12-12; rules in
 * {@link EntranceGate}): through the blown ice gate onto the bridge, and from the castle's hall into the globe with the
 * Christmas tree. Until everybody living is at the entrance, whoever goes beyond it is put back, and those waiting
 * see {@code Waiting for other players (1/3)}. The arena has its own gathering ({@link ArenaEntrance}).
 */
public final class Entrances {
	private static final Map<UUID, Entrances> ACTIVE = new HashMap<>();

	/** One entrance of one Run. */
	private static final class Entrance {
		private final String name;
		private final EntranceGate gate;
		private final Point wait;
		private boolean open;
		private EntranceGate.Step last;

		private Entrance(String name, EntranceGate gate, Point wait) {
			this.name = name;
			this.gate = gate;
			this.wait = wait;
		}
	}

	private final Run run;
	private final Entrance iceGate = new Entrance("the bridge", ValleyLayout.ICE_GATE_ENTRANCE, ValleyLayout.ICE_GATE_WAIT);
	private final Entrance globe = new Entrance("the Christmas tree room", ValleyLayout.GLOBE_ENTRANCE,
			ValleyLayout.GLOBE_WAIT);

	private Entrances(Run run) {
		this.run = run;
	}

	/** At Run start: only Dungeons played in the Snowy Valley have these entrances. */
	public static void start(Run run) {
		if (run.start() != null && ValleyLayout.DIMENSION.equals(run.start().dimension())) {
			ACTIVE.put(run.id(), new Entrances(run));
		}
	}

	public static void runEnded(Run run) {
		ACTIVE.remove(run.id());
	}

	/** Call once per server tick. */
	public static void tick(MinecraftServer server) {
		for (Entrances entrances : List.copyOf(ACTIVE.values())) {
			RunRooms rooms = DungeonsServer.get().runRooms().get(entrances.run.id());
			if (rooms != null) {
				entrances.tick(server, rooms);
			}
		}
	}

	private void tick(MinecraftServer server, RunRooms rooms) {
		Map<UUID, ServerPlayer> players = new LinkedHashMap<>();
		Map<UUID, Point> living = new LinkedHashMap<>();
		for (ServerPlayer player : Participants.living(server, run)) {
			if (!ArenaEntrance.isWatching(player)) {
				players.put(player.getUUID(), player);
				living.put(player.getUUID(), RunController.positionOf(player));
			}
		}
		// The ice gate is a wall until the village is done; the globe only matters if there is a maze.
		if (!rooms.has(Room.RAILS) || rooms.isCleared(Room.RAILS)) {
			tick(server, iceGate, players, living);
		}
		if (rooms.maze().isPresent() && iceGate.open) {
			tick(server, globe, players, living);
		}
	}

	private void tick(MinecraftServer server, Entrance entrance, Map<UUID, ServerPlayer> players,
			Map<UUID, Point> living) {
		if (entrance.open) {
			return;
		}
		EntranceGate.Step step = entrance.gate.tick(living);
		entrance.last = step;
		if (step.open()) {
			entrance.open = true;
			Participants.tell(server, run, "Everybody is here - on to " + entrance.name + "!");
			DungeonsMod.LOGGER.info("Run {} of {}: the party went into {} together", run.id(), run.dungeonName(),
					entrance.name);
			return;
		}
		for (UUID id : step.sentBack()) {
			ServerPlayer player = players.get(id);
			RunController.teleport(server, player, entrance.wait);
			player.setDeltaMovement(Vec3.ZERO);
			player.resetFallDistance();
			player.sendOverlayMessage(waiting(step));
		}
	}

	/**
	 * {@code Waiting for other players (1/3)} for somebody waiting at an entrance that isn't open yet; empty for
	 * anybody else.
	 */
	public static Optional<Component> overlay(Run run, ServerPlayer player) {
		Entrances entrances = ACTIVE.get(run.id());
		if (entrances == null) {
			return Optional.empty();
		}
		for (Entrance entrance : List.of(entrances.iceGate, entrances.globe)) {
			EntranceGate.Step step = entrance.last;
			if (!entrance.open && step != null && (step.atGate().contains(player.getUUID())
					|| step.sentBack().contains(player.getUUID()))) {
				return Optional.of(entrances.waiting(step));
			}
		}
		return Optional.empty();
	}

	private Component waiting(EntranceGate.Step step) {
		Look look = Look.of(run.dungeonName());
		return look.label("Waiting for other players ").append(look.value("(" + step.gathered() + "/" + step.party() + ")"));
	}
}
