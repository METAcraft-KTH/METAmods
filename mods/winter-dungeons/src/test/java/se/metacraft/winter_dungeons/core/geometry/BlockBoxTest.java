package se.metacraft.winter_dungeons.core.geometry;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BlockBoxTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private final BlockBox box = BlockBox.of(
			new BlockLocation(OVERWORLD, 4, 66, -2), new BlockLocation(OVERWORLD, 0, 64, 2));

	@Test
	void containsEveryBlockBetweenTheCornersInclusive() {
		assertTrue(box.contains(OVERWORLD, 0.0, 64.0, -2.0));
		assertTrue(box.contains(OVERWORLD, 4.99, 66.99, 2.99));
		assertTrue(box.contains(OVERWORLD, 2.5, 65.0, 0.5));
	}

	@Test
	void excludesPositionsOutsideOrInAnotherDimension() {
		assertFalse(box.contains(OVERWORLD, 5.0, 65.0, 0.0));
		assertFalse(box.contains(OVERWORLD, -0.01, 65.0, 0.0));
		assertFalse(box.contains("minecraft:the_nether", 2.0, 65.0, 0.0));
	}

	@Test
	void needsBothCornersInOneDimension() {
		assertNull(BlockBox.of(null, new BlockLocation(OVERWORLD, 0, 0, 0)));
		assertNull(BlockBox.of(new BlockLocation(OVERWORLD, 0, 0, 0),
				new BlockLocation("minecraft:the_nether", 0, 0, 0)));
	}
}
