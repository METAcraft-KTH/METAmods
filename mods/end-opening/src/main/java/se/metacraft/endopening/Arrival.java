package se.metacraft.endopening;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Where someone joining late is put: on the shaft's rim, facing in, and which way that is. */
public record Arrival(Vec3 position, float yaw) {

	private static final int DIRECTIONS = 16;

	/** Solid, dry ground a step back from the rim, tried in directions round the shaft from a random one. */
	static @Nullable Arrival find(ServerLevel level, Shaft.State shaft) {
		var centre = shaft.portal();
		double start = level.getRandom().nextDouble() * Math.PI * 2;
		for (int tries = 0; tries < DIRECTIONS; tries++) {
			double angle = start + tries * Math.PI * 2 / DIRECTIONS;
			double cos = Math.cos(angle), sin = Math.sin(angle);
			// Out from the axis to the first column the shaft hasn't cut into.
			for (int distance = 8; distance <= Shaft.REACH + 8; distance++) {
				int x = centre.getX() + (int) Math.round(cos * distance), z = centre.getZ() + (int) Math.round(sin * distance);
				level.getChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
				if (level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) < shaft.rimY() - 4) continue;
				x = centre.getX() + (int) Math.round(cos * (distance + 1));
				z = centre.getZ() + (int) Math.round(sin * (distance + 1));
				var feet = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
				var ground = level.getBlockState(feet.below());
				if (ground.getFluidState().isEmpty() && ground.isSolid() && level.isEmptyBlock(feet) && level.isEmptyBlock(feet.above())) {
					float yaw = (float) Math.toDegrees(Math.atan2(centre.getZ() - z, centre.getX() - x)) - 90;
					return new Arrival(Vec3.atBottomCenterOf(feet), yaw);
				}
				break;
			}
		}
		return null;
	}
}
