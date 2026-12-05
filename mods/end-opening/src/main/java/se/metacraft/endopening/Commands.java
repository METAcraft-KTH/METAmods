package se.metacraft.endopening;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;
import se.metacraft.lib.METAcraftLib;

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

	/** How far from the given position to look for a stronghold, in chunks. */
	private static final int SEARCH_RADIUS = 100;
	private static final double DEFAULT_GATHER_MINUTES = 10;

	public static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			Predicate<CommandSourceStack> admin = PermissionPredicates.require(METAcraftLib.getID("end_opening"), PermissionLevel.GAMEMASTERS)::test;
			// Only suggested once there is somewhere to join; commands are sent again when that changes.
			Predicate<CommandSourceStack> joinable = source -> source.isPlayer() && EndOpeningData.getInstance(source.getServer()).isOpen();
			dispatcher.register(literal("end-opening")
					.then(literal("prepare").requires(admin)
							.executes(ctx -> prepare(ctx.getSource(), BlockPos.containing(ctx.getSource().getPosition()), RandomSource.create().nextLong()))
							.then(argument("near", BlockPosArgument.blockPos())
									.executes(ctx -> prepare(ctx.getSource(), BlockPosArgument.getBlockPos(ctx, "near"), RandomSource.create().nextLong()))
									.then(argument("seed", LongArgumentType.longArg())
											.executes(ctx -> prepare(ctx.getSource(), BlockPosArgument.getBlockPos(ctx, "near"), LongArgumentType.getLong(ctx, "seed"))))))
					.then(literal("start").requires(admin)
							.executes(ctx -> start(ctx.getSource(), DEFAULT_GATHER_MINUTES))
							.then(argument("minutes", DoubleArgumentType.doubleArg(0))
									.executes(ctx -> start(ctx.getSource(), DoubleArgumentType.getDouble(ctx, "minutes")))))
					.then(literal("skip").requires(admin).executes(ctx -> skip(ctx.getSource())))
					.then(literal("stop").requires(admin).executes(ctx -> stop(ctx.getSource())))
					.then(literal("unprepare").requires(admin).executes(ctx -> unprepare(ctx.getSource())))
					.then(literal("join").requires(joinable.or(admin)).executes(ctx -> join(ctx.getSource())))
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

	/**
	 * Vanilla's portal room, a jigsaw piece named for the portal, or a jigsaw piece wrapped in another element type, which is
	 * how Enderscape forces its one portal room in (through Lithostitched) without the template's name showing.
	 */
	private static boolean mayBePortalRoom(StructurePiece piece) {
		if (piece instanceof StrongholdPieces.PortalRoom) return true;
		if (!(piece instanceof PoolElementStructurePiece pool)) return false;
		return !(pool.getElement() instanceof SinglePoolElement single) || single.toString().contains("end_portal");
	}

	private record PortalRoom(BlockPos centre, BoundingBox box) {
	}

	/**
	 * The portal room of the stronghold nearest a position, vanilla's or a jigsaw one such as Enderscape's, generating its
	 * chunks if they are not yet. The frame's middle is found from the frame blocks themselves.
	 */
	private static PortalRoom findPortalRoom(CommandSourceStack source, BlockPos near) throws CommandSyntaxException {
		var level = source.getServer().overworld();
		BlockPos found = level.findNearestMapStructure(StructureTags.EYE_OF_ENDER_LOCATED, near, SEARCH_RADIUS, false);
		if (found == null) throw fail("No stronghold within " + SEARCH_RADIUS * 16 + " blocks of " + near.toShortString());
		var startChunk = level.getChunk(SectionPos.blockToSectionCoord(found.getX()), SectionPos.blockToSectionCoord(found.getZ()), ChunkStatus.STRUCTURE_STARTS, true);
		var rooms = startChunk.getAllStarts().values().stream()
				.flatMap(start -> start.getPieces().stream())
				.filter(Commands::mayBePortalRoom)
				.toList();
		for (StructurePiece room : rooms) {
			var box = room.getBoundingBox();
			Chunks.around(box.getCenter(), Math.max(box.getXSpan(), box.getZSpan()) / 2 + 1, (x, z) -> level.getChunk(x, z));
			long sumX = 0, sumZ = 0;
			int count = 0, y = Integer.MAX_VALUE;
			for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
				if (level.getBlockState(pos).is(Blocks.END_PORTAL_FRAME)) {
					sumX += pos.getX();
					sumZ += pos.getZ();
					y = Math.min(y, pos.getY());
					count++;
				}
			}
			if (count >= 8) {
				return new PortalRoom(new BlockPos(Math.round((float) sumX / count), y, Math.round((float) sumZ / count)), box);
			}
		}
		throw fail("Found the stronghold at " + found.toShortString() + " but not its portal frame");
	}
}
