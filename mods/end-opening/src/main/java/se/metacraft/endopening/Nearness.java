package se.metacraft.endopening;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

/** How close to the frame someone is, across, for how strongly the event's sky and tint reach them: 1 near, 0 far away. */
final class Nearness {

	/** Fully within this far of the frame, easing off to nothing at the outer distance. */
	private static final double FULL = 150, OUTER = 400;

	private Nearness() {
	}

	static float of(Entity entity, BlockPos portal) {
		double distance = Math.hypot(entity.getX() - portal.getX() - 0.5, entity.getZ() - portal.getZ() - 0.5);
		return 1 - Easing.smooth((float) ((distance - FULL) / (OUTER - FULL)));
	}
}
