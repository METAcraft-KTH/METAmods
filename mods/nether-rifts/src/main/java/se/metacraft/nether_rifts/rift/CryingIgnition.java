package se.metacraft.nether_rifts.rift;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import se.metacraft.nether_rifts.RiftMessages;
import se.metacraft.nether_rifts.RiftWorldState;
import se.metacraft.portal_blocker.PortalBlockerSettings;
import se.metacraft.portal_blocker.PortalState;
import se.metacraft.portal_blocker.portal_type.PortalTypeRegistry;

/**
 * Once the nether is open, a closed crying-obsidian frame (any shape) lit with flint and steel or a fire
 * charge opens a rift on purpose; its raid ends with the frame crumbling to nothing. Off while rift mode
 * still holds the nether shut, so the crying obsidian a won raid leaves behind can't be relit straight away.
 * The nether counts as open when rift mode is off ({@code /rifts stabilise}) or when portal-blocker lets
 * nether portals light where the frame stands (staff opened it with portal-blocker): wherever an obsidian
 * frame lights a plain portal, a crying one opens a rift.
 */
public final class CryingIgnition {

	private CryingIgnition() {}

	public static InteractionResult tryOpen(ServerLevel level, Player player, InteractionHand hand, ItemStack stack, BlockHitResult hit) {
		if (level.dimension() != Level.OVERWORLD || !level.getBlockState(hit.getBlockPos()).is(Blocks.CRYING_OBSIDIAN)) {
			return InteractionResult.PASS;
		}
		var start = hit.getBlockPos().relative(hit.getDirection());
		var shape = RiftShape.fill(level, start, RiftShape.FrameTest.of(s -> s.is(Blocks.CRYING_OBSIDIAN)));
		if (shape.isEmpty() || netherShut(level, shape.get())) {
			return InteractionResult.PASS;
		}
		var rift = RiftData.get(level).open(level, shape.get(), true);
		RiftMessages.warn(level, rift);
		Ignition.use(player, hand, stack);
		return InteractionResult.SUCCESS_SERVER;
	}

	/** Rift mode is on and portal-blocker wouldn't let a nether portal light in this frame. */
	private static boolean netherShut(ServerLevel level, RiftShape shape) {
		var server = level.getServer();
		return RiftWorldState.get(server).riftMode() && PortalBlockerSettings.getInstance(server).isPortalBlocked(
				PortalTypeRegistry.NETHER, level.dimension(), PortalState.BlockingType.ACTIVATION, shape.blocks()
		);
	}
}
