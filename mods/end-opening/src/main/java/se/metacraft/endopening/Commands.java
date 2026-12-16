package se.metacraft.endopening;

import net.fabricmc.fabric.api.permission.v1.PermissionContext;
import net.minecraft.commands.arguments.DoubleArgument;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.LongArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;
import se.metacraft.lib.METAcraftLib;
import se.metacraft.lib.util.METAPermissionPredicates;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * {@code /end-opening}: for admins, {@code prepare} a stronghold, {@code start} the countdown (or move its end while it runs),
 * {@code skip} ahead, {@code stop} it, and {@code unprepare} to fill the shaft back in; for everyone, {@code join} once the
 * End is open.
 */
public class Commands {

	/** How far, horizontally in blocks, the portal may be from the given position; further away, prepare fails. */
	private static final int MAX_DISTANCE = 128;
	private static final double DEFAULT_GATHER_MINUTES = 10;

	private static boolean isOpen(@Nullable MinecraftServer server) {
		if (server == null) return false;
		return EndOpeningData.getInstance(server).isOpen();
	}

	public static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			Predicate<CommandSourceStack> admin = PermissionPredicates.require(METAcraftLib.getID("end_opening"), PermissionLevel.GAMEMASTERS);
			// Only suggested once there is somewhere to join; commands are sent again when that changes.
			Predicate<CommandSourceStack> joinable = PermissionPredicates.custom(
				source -> source.type() == PermissionContext.Type.PLAYER && isOpen(source.get(PermissionContext.SERVER)),
				false
			);
			dispatcher.register(literal("end-opening")
					.then(literal("prepare").requires(admin)
							.executes(ctx -> prepare(ctx.getSource(), BlockPos.containing(ctx.getSource().getPosition()), RandomSource.create().nextLong()))
							.then(argument("near", BlockPosArgument.blockPos())
									.executes(ctx -> prepare(ctx.getSource(), BlockPosArgument.getBlockPos(ctx, "near"), RandomSource.create().nextLong()))
									.then(argument("seed", LongArgument.longArg())
											.executes(ctx -> prepare(ctx.getSource(), BlockPosArgument.getBlockPos(ctx, "near"), LongArgument.getLong(ctx, "seed"))))))
					.then(literal("start").requires(admin)
							.executes(ctx -> start(ctx.getSource(), DEFAULT_GATHER_MINUTES))
							.then(argument("minutes", DoubleArgument.doubleArg(0))
									.executes(ctx -> start(ctx.getSource(), DoubleArgument.getDouble(ctx, "minutes")))))
					.then(literal("skip").requires(admin).executes(ctx -> skip(ctx.getSource())))
					.then(literal("stop").requires(admin).executes(ctx -> stop(ctx.getSource())))
					.then(literal("unprepare").requires(admin).executes(ctx -> unprepare(ctx.getSource())))
					.then(literal("join").requires(
						METAPermissionPredicates.or(joinable, admin)
					).executes(ctx -> join(ctx.getSource())))
			);
		});
	}

	private static int prepare(CommandSourceStack source, BlockPos near, long seed) throws CommandSyntaxException {
		var data = EndOpeningData.getInstance(source.getServer());
		if (data.isRunning()) throw fail("The event is running; stop it first");
		var room = findPortalRoom(source, near);
		var portal = room.centre();
		var old = data.getPortal();
		data.prepare(portal, room.box(), seed, source);
		String filled = old != null && !old.equals(portal) ? "Filled in the shaft at " + old.toShortString() + ". " : "";
		source.sendSuccess(() -> Component.literal(filled + "Carving a shaft down to the portal at " + portal.toShortString() + " (seed " + seed + ")…"), true);
		return 1;
	}

	private static int start(CommandSourceStack source, double minutes) throws CommandSyntaxException {
		var data = EndOpeningData.getInstance(source.getServer());
		switch (data.getPhase()) {
			case NONE -> throw fail("There's no shaft yet; run /end-opening prepare first");
			case PREPARING -> throw fail("The shaft is still being carved (" + data.carvedPercent() + "%)");
			case ANIMATING -> throw fail("Too late: the eyes are already going in");
			default -> {
			}
		}
		long ticks = Math.round(minutes * 60 * 20);
		if (data.getPhase() == EndOpeningData.Phase.GATHERING) {
			data.reschedule(ticks);
			source.sendSuccess(() -> Component.literal("Moved the countdown: the End now opens in " + Herald.formatTime(ticks)), true);
			return 1;
		}
		data.start(ticks);
		source.sendSuccess(() -> Component.literal("Started the event: the End opens in " + Herald.formatTime(ticks)), true);
		return 1;
	}

	private static int skip(CommandSourceStack source) throws CommandSyntaxException {
		var data = EndOpeningData.getInstance(source.getServer());
		if (!data.skip()) throw fail("There's nothing to skip; the event isn't running");
		source.sendSuccess(() -> Component.literal("Skipped ahead: " + switch (data.getPhase()) {
			case ANIMATING -> "the eyes are going in";
			case LIT -> "the portal is lit";
			default -> "the event is over";
		}), true);
		return 1;
	}

	private static int stop(CommandSourceStack source) throws CommandSyntaxException {
		var data = EndOpeningData.getInstance(source.getServer());
		if (!data.isRunning() && !data.isOpen()) throw fail("There's no event to stop");
		data.reset();
		source.sendSuccess(() -> Component.literal("Stopped the event: the frame is empty and the End locked again. The shaft stays."), true);
		return 1;
	}

	private static int unprepare(CommandSourceStack source) throws CommandSyntaxException {
		var data = EndOpeningData.getInstance(source.getServer());
		var portal = data.getPortal();
		if (portal == null) throw fail("There's no shaft to fill in");
		if (data.isRunning()) throw fail("The event is running; stop it first");
		data.unprepare();
		source.sendSuccess(() -> Component.literal("Filled the shaft at " + portal.toShortString() + " back in"), true);
		return 1;
	}

	private static int join(CommandSourceStack source) throws CommandSyntaxException {
		var player = source.getPlayerOrException();
		var data = EndOpeningData.getInstance(source.getServer());
		if (!data.isOpen()) throw fail("The End isn't open yet");
		if (!data.isJoinAllowed()) throw fail("Joining is turned off");
		if (player.level().dimension() == Level.END) throw fail("You're already in the End");
		if (data.isAtPortal(player)) throw fail("You're already at the portal");
		var arrival = data.arrivalSpot();
		if (arrival == null) throw fail("Couldn't find a safe spot at the portal; try again in a moment");
		var at = arrival.position();
		player.teleportTo(source.getServer().overworld(), at.x, at.y, at.z, Set.of(), arrival.yaw(), 20, true);
		return 1;
	}

	private static CommandSyntaxException fail(String message) {
		return new SimpleCommandExceptionType(Component.literal(message)).create();
	}

	private record PortalRoom(BlockPos centre, BoundingBox box) {
	}

	/** Frames of one portal ring lie within this many blocks of each other horizontally (a ring is 5 by 5). */
	private static final int RING_REACH = 4;

	/**
	 * The portal nearest a position, found from the end portal frame blocks themselves, so it does not matter how the
	 * stronghold got there (generated, or placed with /place) or what its pieces are. Looks within {@link #MAX_DISTANCE}
	 * blocks of the position, loading (and so generating, if new) the chunks there. Needs a ring of at least 8 frames.
	 */
	private static PortalRoom findPortalRoom(CommandSourceStack source, BlockPos near) throws CommandSyntaxException {
		var level = source.getServer().overworld();
		List<BlockPos> frames = new ArrayList<>();
		Chunks.around(near, MAX_DISTANCE, (x, z) -> {
			var chunk = level.getChunk(x, z);
			var sections = chunk.getSections();
			for (int i = 0; i < sections.length; i++) {
				// The palette check rejects almost every section without looking at a single block.
				if (!sections[i].maybeHas(state -> state.is(Blocks.END_PORTAL_FRAME))) continue;
				int baseY = chunk.getSectionYFromSectionIndex(i) << 4;
				for (int dy = 0; dy < 16; dy++) {
					for (int dz = 0; dz < 16; dz++) {
						for (int dx = 0; dx < 16; dx++) {
							if (!sections[i].getBlockState(dx, dy, dz).is(Blocks.END_PORTAL_FRAME)) continue;
							var pos = new BlockPos((x << 4) + dx, baseY + dy, (z << 4) + dz);
							if (horizontalDistance(pos, near) <= MAX_DISTANCE) frames.add(pos);
						}
					}
				}
			}
		});
		frames.sort(Comparator.comparingDouble(pos -> horizontalDistance(pos, near)));
		for (BlockPos start : frames) {
			var ring = frames.stream()
					.filter(pos -> pos.getY() == start.getY() && Math.abs(pos.getX() - start.getX()) <= RING_REACH && Math.abs(pos.getZ() - start.getZ()) <= RING_REACH)
					.toList();
			if (ring.size() < 8) continue;
			long sumX = 0, sumZ = 0;
			for (BlockPos pos : ring) {
				sumX += pos.getX();
				sumZ += pos.getZ();
			}
			var centre = new BlockPos(Math.round((float) sumX / ring.size()), start.getY(), Math.round((float) sumZ / ring.size()));
			// Without the stronghold's own pieces the room is not known, so take the area round the frame: enough to keep the dais, stairs and lava.
			var box = new BoundingBox(centre.getX() - 7, centre.getY() - 4, centre.getZ() - 7, centre.getX() + 7, centre.getY() + 4, centre.getZ() + 7);
			return new PortalRoom(centre, box);
		}
		throw fail("No end portal frame ring within " + MAX_DISTANCE + " blocks of " + near.toShortString());
	}

	private static double horizontalDistance(BlockPos a, BlockPos b) {
		return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
	}
}
