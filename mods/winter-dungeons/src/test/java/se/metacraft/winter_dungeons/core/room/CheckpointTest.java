package se.metacraft.winter_dungeons.core.room;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CheckpointTest {
	@Test
	void beingSentBackCostsFourHealth() {
		assertEquals(16f, Checkpoint.healthAfter(20f, 4));
		assertEquals(1f, Checkpoint.healthAfter(5f, 4));
	}

	@Test
	void itNeverKills() {
		assertEquals(1f, Checkpoint.healthAfter(4f, 4));
		assertEquals(1f, Checkpoint.healthAfter(1.5f, 4));
		assertEquals(1f, Checkpoint.healthAfter(20f, 1000));
	}

	@Test
	void itNeverHeals() {
		assertEquals(0.5f, Checkpoint.healthAfter(0.5f, 4));
		assertEquals(20f, Checkpoint.healthAfter(20f, 0));
	}
}
