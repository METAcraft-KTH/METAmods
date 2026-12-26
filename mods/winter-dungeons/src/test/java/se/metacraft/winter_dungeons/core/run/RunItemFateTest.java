package se.metacraft.winter_dungeons.core.run;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RunItemFateTest {
	private static final UUID RUN = new UUID(0, 1);
	private static final UUID OTHER_RUN = new UUID(0, 2);

	private static RunItemFate fate(UUID itemRun, UUID holdersRun, UUID... active) {
		return RunItemFate.of(itemRun, List.of(active)::contains, Optional.ofNullable(holdersRun));
	}

	@Test
	void aLivingParticipantKeepsItemsOfTheirRun() {
		assertEquals(RunItemFate.KEEP, fate(RUN, RUN, RUN));
	}

	@Test
	void anybodyElsesGoBackWhileTheRunIsActive() {
		assertEquals(RunItemFate.RETURN, fate(RUN, null, RUN));
		assertEquals(RunItemFate.RETURN, fate(RUN, OTHER_RUN, RUN, OTHER_RUN));
	}

	@Test
	void itemsOfAClearedRoomAreRemoved() {
		assertEquals(RunItemFate.REMOVE, RunItemFate.of(RUN, List.of(RUN)::contains, true, false, Optional.of(RUN),
				Optional.of(RUN)));
		assertEquals(RunItemFate.REMOVE, RunItemFate.of(RUN, List.of(RUN)::contains, true, true, Optional.of(RUN),
				Optional.of(RUN)));
	}

	@Test
	void aFallenParticipantKeepsToolsButNotOtherItems() {
		assertEquals(RunItemFate.KEEP, RunItemFate.of(RUN, List.of(RUN)::contains, false, true, Optional.empty(),
				Optional.of(RUN)));
		assertEquals(RunItemFate.RETURN, RunItemFate.of(RUN, List.of(RUN)::contains, false, false, Optional.empty(),
				Optional.of(RUN)));
		assertEquals(RunItemFate.RETURN, RunItemFate.of(RUN, List.of(RUN)::contains, false, true, Optional.empty(),
				Optional.empty()));
	}

	@Test
	void itemsOfAnEndedRunAreRemovedFromEveryone() {
		assertEquals(RunItemFate.REMOVE, fate(RUN, null));
		assertEquals(RunItemFate.REMOVE, fate(RUN, OTHER_RUN, OTHER_RUN));
	}
}
