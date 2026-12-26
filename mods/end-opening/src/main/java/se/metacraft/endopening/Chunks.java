package se.metacraft.endopening;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

import java.util.function.BiConsumer;

final class Chunks {

	private Chunks() {
	}

	/** Every chunk with a column within {@code reach} blocks of {@code centre} on both axes, by its coordinates. */
	static void around(BlockPos centre, int reach, BiConsumer<Integer, Integer> action) {
		int minX = SectionPos.blockToSectionCoord(centre.getX() - reach), maxX = SectionPos.blockToSectionCoord(centre.getX() + reach);
		int minZ = SectionPos.blockToSectionCoord(centre.getZ() - reach), maxZ = SectionPos.blockToSectionCoord(centre.getZ() + reach);
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				action.accept(x, z);
			}
		}
	}
}
