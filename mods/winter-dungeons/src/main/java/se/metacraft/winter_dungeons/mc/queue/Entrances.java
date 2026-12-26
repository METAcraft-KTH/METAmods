package se.metacraft.winter_dungeons.mc.queue;

import se.metacraft.winter_dungeons.core.dungeon.ValleyLayout;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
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
import se.metacraft.winter_dungeons.mc.run.RunJournalData;
import se.metacraft.winter_dungeons.mc.util.Look;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The party goes into each new part of the Snowy Valley together the first time (user, 2026-12-12; rules in
 * {@link EntranceGate}): through the blown ice gate onto the bridge, and from the castle's hall into the globe with the
 * Christmas tree. Until everybody living is at the entrance, an invisible wall of barriers with red particles stands in
 * the doorway (user, 2026-12-21: instead of putting whoever walks through back), and those waiting see
 * {@code Waiting for other players (1/3)}. Whoever still gets beyond is put back. The wall goes through the Run journal,
 * so it is gone after the Run whatever happens. The arena has its own gathering ({@link ArenaEntrance}).
 */
public final class Entrances {
	private static final Map<UUID, Entrances> ACTIVE = new HashMap<>();
	private static final DustParticleOptions WALL_DUST = new DustParticleOptions(0xE3262E, 1.2f);
	/** Ticks between two puffs of the wall's particles. */
	private static final int WALL_DUST_EVERY = 4;
	/** One particle per this many blocks of wall, each puff. */
	private static final int BLOCKS_PER_DUST = 6;

	/** One entrance of one Run. */
	private static final class Entrance {
		private final String name;
		private final EntranceGate gate;
		private final BlockBox wall;
		private final Point wait;
		/** The barriers this Run put in the doorway. */
		private final List<BlockPos> barriers = new ArrayList<>();
		private boolean open;
		private EntranceGate.Step last;

		private Entrance(String name, EntranceGate gate, BlockBox wall, Point wait) {
			this.name = name;
			this.gate = gate;
			this.wall = wall;
			this.wait = wait;
		}
	}

	private final Run run;
	private final Entrance iceGate = new Entrance("the bridge", ValleyLayout.ICE_GATE_ENTRANCE, ValleyLayout.ICE_GATE_WALL,
			ValleyLayout.ICE_GATE_WAIT);
	private final Entrance globe = new Entrance("the Christmas tree room", ValleyLayout.GLOBE_ENTRANCE,
			ValleyLayout.GLOBE_WALL, ValleyLayout.GLOBE_WAIT);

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
		ServerLevel level = RunController.level(server, entrance.wall.dimension());
		if (step.open()) {
			entrance.open = true;
			if (level != null) {
				takeDownWall(level, entrance);
			}
			Participants.tell(server, run, "Everybody is here - on to " + entrance.name + "!");
			DungeonsMod.LOGGER.info("Run {} of {}: the party went into {} together", run.id(), run.dungeonName(),
					entrance.name);
			return;
		}
		if (level != null) {
			buildWall(level, entrance);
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
	 * Fills the doorway's air with barriers, every tick so that blocks cleared later (the blown ice) are walled up too,
	 * and puffs red particles over it now and then so it can be seen.
	 */
	private void buildWall(ServerLevel level, Entrance entrance) {
		BlockBox wall = entrance.wall;
		RunJournalData journal = RunJournalData.get(level.getServer());
		for (BlockPos pos : BlockPos.betweenClosed(wall.minX(), wall.minY(), wall.minZ(), wall.maxX(), wall.maxY(), wall.maxZ())) {
			if (level.getBlockState(pos).isAir() && journal.set(level, pos, Blocks.BARRIER.defaultBlockState(), run.id())) {
				entrance.barriers.add(pos.immutable());
			}
		}
		if (level.getGameTime() % WALL_DUST_EVERY == 0 && !entrance.barriers.isEmpty()) {
			double halfX = (wall.maxX() - wall.minX() + 1) / 2.0;
			double halfY = (wall.maxY() - wall.minY() + 1) / 2.0;
			double halfZ = (wall.maxZ() - wall.minZ() + 1) / 2.0;
			int count = Math.max(1, entrance.barriers.size() / BLOCKS_PER_DUST);
			level.sendParticles(WALL_DUST, wall.minX() + halfX, wall.minY() + halfY, wall.minZ() + halfZ, count,
					halfX / 2, halfY / 2, halfZ / 2, 0);
		}
	}

	/** The party is together: the doorway is open again. */
	private void takeDownWall(ServerLevel level, Entrance entrance) {
		RunJournalData journal = RunJournalData.get(level.getServer());
		for (BlockPos pos : entrance.barriers) {
			if (level.getBlockState(pos).is(Blocks.BARRIER)) {
				journal.set(level, pos, Blocks.AIR.defaultBlockState(), run.id());
			}
		}
		entrance.barriers.clear();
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
