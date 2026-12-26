package se.metacraft.winter_dungeons.mc.run;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.BedBlock;
import se.metacraft.winter_dungeons.core.dungeon.ValleyLayout;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.util.Look;

import java.util.Optional;

/**
 * Nobody sets their spawn in a Dungeon with a bed (user, 2026-12-16): right-clicking one does nothing for a Participant
 * of an active Run, nor for anybody in the Snowy Valley.
 */
public final class Beds {
	/** Used for the message's colours when the player isn't in a Run. */
	private static final String VALLEY_DUNGEON = "Winter";

	private Beds() {
	}

	public static void init() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(player instanceof ServerPlayer user) || !(level.getBlockState(hit.getBlockPos()).getBlock() instanceof BedBlock)) {
				return InteractionResult.PASS;
			}
			DungeonsServer state = DungeonsServer.current();
			Optional<Run> run = state == null ? Optional.empty() : state.runs().runOf(user.getUUID());
			if (run.isEmpty() && !RunController.dimensionOf(user).equals(ValleyLayout.DIMENSION)) {
				return InteractionResult.PASS;
			}
			if (hand == InteractionHand.MAIN_HAND) { // one message per click, not one per hand
				Look look = Look.of(run.map(Run::dungeonName).orElse(VALLEY_DUNGEON));
				user.sendSystemMessage(look.message("You can't sleep or set your spawn in the dungeon"));
			}
			return InteractionResult.FAIL;
		});
	}
}
