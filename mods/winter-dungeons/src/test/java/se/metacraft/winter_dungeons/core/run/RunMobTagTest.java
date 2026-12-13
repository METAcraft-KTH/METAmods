package se.metacraft.winter_dungeons.core.run;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RunMobTagTest {
	@Test
	void runEntitiesAreToldFromRunMobs() {
		String run = RunMobTag.of(new java.util.UUID(0, 1));

		assertTrue(RunMobTag.isRunEntity(java.util.Set.of(run, RunMobTag.ENTITY)));
		assertFalse(RunMobTag.isRunEntity(java.util.Set.of(run, RunMobTag.MARK)));
	}

	private static final UUID RUN = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");

	@Test
	void runTagNamesTheRun() {
		assertEquals("dungeons.run.123e4567-e89b-12d3-a456-426614174000", RunMobTag.of(RUN));
	}

	@Test
	void runIsReadBackFromAMobsTags() {
		assertEquals(Optional.of(RUN), RunMobTag.runOf(Set.of("other", RunMobTag.MARK, RunMobTag.of(RUN))));
		assertEquals(Optional.empty(), RunMobTag.runOf(Set.of("other", "dungeons.run.not-a-uuid")));
	}

	@Test
	void mobOfAnEndedRunIsLeftOver() {
		Set<String> tags = Set.of(RunMobTag.MARK, RunMobTag.of(RUN));

		assertEquals(Optional.of(RunMobTag.of(RUN)), RunMobTag.leftOver(tags, run -> false));
		assertEquals(Optional.empty(), RunMobTag.leftOver(tags, run -> run.equals(RUN)));
		assertEquals(Optional.empty(), RunMobTag.leftOver(Set.of("zombie"), run -> false));
	}

	@Test
	void onlyAMobStillTaggedWithItsRunIsSafeFromSunlight() {
		assertTrue(RunMobTag.sunproof(Set.of(RunMobTag.MARK, RunMobTag.of(RUN))));
		assertFalse(RunMobTag.sunproof(Set.of(RunMobTag.MARK)), "released mobs burn again");
		assertFalse(RunMobTag.sunproof(Set.of("zombie")));
	}
}
