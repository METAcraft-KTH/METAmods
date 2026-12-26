package se.metacraft.winter_dungeons.core.run;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class RunJournalTest {
	private static final UUID RUN = new UUID(0, 1);
	private static final UUID OTHER_RUN = new UUID(0, 2);

	private static BlockLocation block(int x) {
		return new BlockLocation("minecraft:overworld", x, 64, 0);
	}

	private static RunJournal.Entry<String> entry(UUID run, int x, String original, String placed) {
		return new RunJournal.Entry<>(run, block(x), original, placed);
	}

	private static Set<RunJournal.Entry<String>> set(List<RunJournal.Entry<String>> entries) {
		return entries.stream().collect(Collectors.toSet());
	}

	@Test
	void aRunsChangesComeBackWhenItEndsAndOnlyOnce() {
		RunJournal<String> journal = new RunJournal<>(List.of());
		journal.changed(RUN, block(1), "bars", "air");
		journal.changed(RUN, block(2), "chest", "air");

		assertEquals(Set.of(entry(RUN, 1, "bars", "air"), entry(RUN, 2, "chest", "air")), set(journal.endRun(RUN)));
		assertEquals(List.of(), journal.endRun(RUN));
		assertEquals(List.of(), journal.endAll());
	}

	@Test
	void otherRunsChangesStay() {
		RunJournal<String> journal = new RunJournal<>(List.of());
		journal.changed(RUN, block(1), "bars", "air");
		journal.changed(OTHER_RUN, block(2), "leaves", "air");

		assertEquals(List.of(entry(RUN, 1, "bars", "air")), journal.endRun(RUN));
		assertEquals(List.of(entry(OTHER_RUN, 2, "leaves", "air")), journal.endRun(OTHER_RUN));
	}

	@Test
	void aBlockChangedTwiceGoesBackToWhatItWasFirst() {
		RunJournal<String> journal = new RunJournal<>(List.of());
		journal.changed(RUN, block(1), "log", "air");
		journal.changed(RUN, block(1), "air", "gold");

		assertEquals(List.of(entry(RUN, 1, "log", "gold")), journal.endRun(RUN));
	}

	@Test
	void aRestoredBlockIsKeptUntilTheWorldIsSavedSoACrashBeforeThatStillRestoresIt() {
		RunJournal<String> journal = new RunJournal<>(List.of());
		journal.changed(RUN, block(1), "bars", "air");
		journal.endRun(RUN);

		RunJournal<String> afterCrash = new RunJournal<>(journal.entries());
		assertEquals(List.of(entry(RUN, 1, "bars", "air")), afterCrash.endAll());

		assertTrue(journal.worldSaved());
		assertEquals(List.of(), journal.entries());
		assertFalse(journal.worldSaved());
	}

	@Test
	void savingTheWorldDuringARunForgetsNothing() {
		RunJournal<String> journal = new RunJournal<>(List.of());
		journal.changed(RUN, block(1), "bars", "air");

		assertFalse(journal.worldSaved());
		assertEquals(List.of(entry(RUN, 1, "bars", "air")), journal.endRun(RUN));
	}

	@Test
	void theNextRunChangingARestoredBlockStartsOver() {
		RunJournal<String> journal = new RunJournal<>(List.of());
		journal.changed(RUN, block(1), "bars", "air");
		journal.endRun(RUN);

		journal.changed(OTHER_RUN, block(1), "new bars", "air");

		assertFalse(journal.worldSaved());
		assertEquals(List.of(entry(OTHER_RUN, 1, "new bars", "air")), journal.endRun(OTHER_RUN));
	}

	@Test
	void everythingComesBackAtServerStopAndStart() {
		RunJournal<String> journal = new RunJournal<>(List.of(entry(RUN, 1, "bars", "air")));
		journal.changed(OTHER_RUN, block(2), "leaves", null);

		assertEquals(Set.of(entry(RUN, 1, "bars", "air"), entry(OTHER_RUN, 2, "leaves", null)), set(journal.endAll()));
	}
}
