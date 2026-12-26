package se.metacraft.winter_dungeons.mc.room;

import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.room.Checkpoint;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.Variant;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.boss.ArenaEntrance;
import se.metacraft.winter_dungeons.mc.bridge.Bridge;
import se.metacraft.winter_dungeons.mc.castle.CastleGuards;
import se.metacraft.winter_dungeons.mc.jigsaw.Jigsaws;
import se.metacraft.winter_dungeons.mc.loot.LootCeremony;
import se.metacraft.winter_dungeons.mc.maze.Maze;
import se.metacraft.winter_dungeons.mc.presents.Presents;
import se.metacraft.winter_dungeons.mc.queue.Entrances;
import se.metacraft.winter_dungeons.mc.rails.Rails;
import se.metacraft.winter_dungeons.mc.run.Participants;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.RunEntities;
import se.metacraft.winter_dungeons.mc.run.RunItems;
import se.metacraft.winter_dungeons.mc.run.RunJournalData;
import se.metacraft.winter_dungeons.mc.run.StoryTeller;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

/**
 * What all Rooms share (SPEC.md section 16; rules in {@link RunRooms}): starting and ending them with the Run, opening
 * Gates and sending Participants back to checkpoints. Each Room's gameplay sits on top.
 */
public final class RoomController {
	private RoomController() {
	}

	public static void init() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> allowDamage(entity, source));
	}

	/**
	 * Nothing but an attacker hurts somebody who has left a Room's course, such as the floor they land on: they are sent
	 * back at the end of the tick, which never kills.
	 */
	private static boolean allowDamage(LivingEntity entity, DamageSource source) {
		if (entity instanceof ServerPlayer winner && LootCeremony.isIn(winner)) {
			return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
		}
		return !(entity instanceof ServerPlayer player) || DungeonsServer.current() == null || source.getEntity() != null
				|| source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || runOfLiving(player).isEmpty()
				|| !Bridge.isFallingOff(player);
	}

	/** At Run start, before anything of the Run spawns. */
	public static void start(MinecraftServer server, Run run, Dungeon dungeon) {
		RunRooms rooms = RunRooms.of(dungeon);
		DungeonsServer.get().preparation().runStarted(server, dungeon, rooms);
		DungeonsServer.get().runRooms().put(run.id(), rooms);
		Rails.start(server, run, rooms);
		Bridge.start(run, rooms);
		CastleGuards.start(run);
		Maze.start(server, run, rooms);
		ArenaEntrance.start(run, rooms);
		Entrances.start(run);
		Presents.start(server, run, rooms);
	}

	/**
	 * {@code /dungeon <name> room <room> variant <variant> save}: its template, then (if that worked) its setup.
	 * Rules only the world can tell go before the template is written.
	 */
	public static Variant saveVariant(MinecraftServer server, Dungeon dungeon, Room room, String name) throws DungeonException {
		DungeonsServer state = DungeonsServer.get();
		Variant variant = dungeon.requireVariant(room, name);
		BlockBox build = dungeon.checkVariantSave(room, name, state.runs());
		VariantPicksData.get(server).picks().checkNotPastedOver(dungeon.name(), room, variant.name(), build);
		ServerLevel level = loaded(server, build, "Variant " + variant.name());
		writeTemplate(level, build, state.store().variantFile(dungeon.name(), room, variant.name()),
				"Variant " + variant.name());
		Variant saved = dungeon.saveVariant(room, name, System.currentTimeMillis());
		state.save(dungeon);
		return saved;
	}

	/** The build's level; refused unless all of it is loaded. */
	private static ServerLevel loaded(MinecraftServer server, BlockBox build, String what) throws DungeonException {
		ServerLevel level = RunController.level(server, build.dimension());
		if (level == null || !AreaBuild.isLoaded(level, build)) {
			throw new DungeonException(what + " isn't fully loaded - stand closer to it");
		}
		return level;
	}

	private static void writeTemplate(ServerLevel level, BlockBox build, Path file, String what) throws DungeonException {
		try {
			VariantTemplate.save(level, build, file);
		} catch (IOException e) {
			DungeonsMod.LOGGER.error("Can't write the template of {}", what, e);
			throw new DungeonException("The template of " + what + " can't be written (see the log)");
		}
	}

	public static Variant removeVariant(Dungeon dungeon, Room room, String name) throws DungeonException {
		Variant removed = dungeon.removeVariant(room, name);
		DungeonsServer.get().save(dungeon);
		DungeonsServer.get().store().deleteVariant(dungeon.name(), room, removed.name());
		return removed;
	}

	/** The Dungeon no longer has this Room, nor its Variants. */
	public static void remove(MinecraftServer server, Dungeon dungeon, Room room) throws DungeonException {
		dungeon.removeRoom(room);
		DungeonsServer.get().save(dungeon);
		DungeonsServer.get().store().deleteVariants(dungeon.name(), room);
		VariantPicksData picks = VariantPicksData.get(server);
		picks.picks().forget(dungeon.name(), room);
		picks.setDirty();
	}

	/** At Run end (any cause), after the Participants went out: everything the Run put into the world goes. */
	public static void runEnded(MinecraftServer server, Run run) {
		DungeonsServer.get().runRooms().remove(run.id());
		Rails.runEnded(server, run);
		Bridge.runEnded(run);
		CastleGuards.runEnded(run);
		Jigsaws.runEnded(run);
		Maze.runEnded(run);
		ArenaEntrance.runEnded(server, run);
		LootCeremony.runEnded(server, run);
		Entrances.runEnded(run);
		StoryTeller.runEnded(run);
		RunItems.runEnded(server, run.id());
		RunEntities.runEnded(server, run.id());
		RunJournalData.get(server).restore(server, run.id());
	}

	/** The Room's objective is done: its Gate opens for the rest of the Run. Returns whether it wasn't cleared before. */
	public static boolean clear(MinecraftServer server, Run run, Room room) {
		RunRooms rooms = DungeonsServer.get().runRooms().get(run.id());
		Optional<BlockBox> gate = rooms == null ? Optional.empty() : rooms.clear(room);
		gate.ifPresent(box -> {
			int opened = open(server, run, box);
			DungeonsMod.LOGGER.info("Run {} of {}: Room {} cleared, Gate opened ({} block(s))", run.id(),
					run.dungeonName(), room.displayName(), opened);
			// What is left of the Room's items isn't needed any more (user, 2026-12-12).
			if (room == Room.RAILS) {
				Rails.cleared(server, run);
			}
			RunItems.roomCleared(server, run.id(), room);
		});
		return gate.isPresent();
	}

	/** {@code /dungeon <name> room <room> clear}: for an admin testing, or helping a stuck party. */
	public static void clearByAdmin(MinecraftServer server, Dungeon dungeon, Room room) throws DungeonException {
		DungeonsServer state = DungeonsServer.get();
		Run run = state.runs().active(dungeon.name())
				.orElseThrow(() -> new DungeonException(dungeon.name() + " has no active Run"));
		RunRooms rooms = state.runRooms().get(run.id());
		if (rooms == null || !rooms.has(room)) {
			throw new DungeonException("This Run has no " + room.displayName() + " Room");
		}
		if (!clear(server, run, room)) {
			throw new DungeonException("Room " + room.displayName() + " is already cleared");
		}
	}

	private static int open(MinecraftServer server, Run run, BlockBox gate) {
		ServerLevel level = RunController.level(server, gate.dimension());
		if (level == null) {
			return 0;
		}
		RunJournalData journal = RunJournalData.get(server);
		// A gate of plain ice in a frame (user, 2026-12-11: the ice wall's gate) loses its ice, not the frame.
		boolean ice = false;
		for (BlockPos pos : BlockPos.betweenClosed(gate.minX(), gate.minY(), gate.minZ(), gate.maxX(), gate.maxY(),
				gate.maxZ())) {
			ice |= level.getBlockState(pos).is(Blocks.ICE);
		}
		int opened = 0;
		for (BlockPos pos : BlockPos.betweenClosed(gate.minX(), gate.minY(), gate.minZ(), gate.maxX(), gate.maxY(),
				gate.maxZ())) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir() && (!ice || state.is(Blocks.ICE))
					&& journal.set(level, pos, Blocks.AIR.defaultBlockState(), run.id())) {
				opened++;
			}
		}
		return opened;
	}

	/** A Participant left the Room's course: back to its checkpoint. */
	public static void sendBack(ServerPlayer player, Room room) {
		runOfLiving(player).flatMap(run -> Optional.ofNullable(DungeonsServer.get().runRooms().get(run.id())))
				.flatMap(rooms -> rooms.checkpoint(room)).ifPresent(at -> sendBack(player, at));
	}

	/**
	 * Back to a checkpoint (Rooms with several pass the Participant's own). Costs health but never kills and isn't
	 * falling: no damage is dealt, so neither armour, totems nor {@code Spectating.allowDeath} are involved. Only
	 * living Participants are sent back.
	 */
	public static void sendBack(ServerPlayer player, Point checkpoint) {
		if (runOfLiving(player).isEmpty()) {
			return;
		}
		RunController.teleport(player.level().getServer(), player, checkpoint);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
		player.clearFire();
		float health = Checkpoint.healthAfter(player.getHealth(), DungeonsServer.get().config().rooms().checkpointDamage());
		if (health < player.getHealth()) {
			player.setHealth(health);
			player.level().broadcastDamageEvent(player, player.damageSources().generic());
		}
	}

	private static Optional<Run> runOfLiving(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		return DungeonsServer.get().runs().runOf(player.getUUID())
				.filter(run -> Participants.status(server, run, player.getUUID()).living());
	}
}
