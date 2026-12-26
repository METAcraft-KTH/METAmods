package se.metacraft.winter_dungeons.core.presents;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.run.EndCause;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PresentsLedgerTest {
	private static final UUID ALEX = new UUID(0, 1);
	private static final UUID SAM = new UUID(0, 2);
	private static final UUID RUN = new UUID(1, 1);
	private static final UUID OTHER = new UUID(1, 2);

	private final PresentsLedger ledger = new PresentsLedger();

	private static PresentsTally tally(UUID run, String dungeon, int carried, int turnedIn) {
		return new PresentsTally(run, dungeon, Difficulty.HARD, List.of(ALEX, SAM), 16, carried, turnedIn);
	}

	@Test
	void theEndOfARunRecordsWhatIsCarriedAndTurnedIn() {
		for (EndCause cause : EndCause.values()) {
			UUID run = UUID.randomUUID();
			ledger.update(tally(run, "Winter", 0, 0));
			ledger.update(tally(run, "Winter", 3, 5));

			assertEquals(Optional.of(new PresentsResult(tally(run, "Winter", 3, 5), cause, 777)),
					ledger.ended(run, cause, 777));
			assertEquals(Optional.of(new PresentsResult(tally(run, "Winter", 3, 5), cause, 777)), ledger.last("winter"));
		}
		assertEquals(4, ledger.results().size());
		assertEquals(List.of(), ledger.active());
	}

	@Test
	void aRunIsRecordedOnce() {
		ledger.update(tally(RUN, "Winter", 1, 0));
		ledger.ended(RUN, EndCause.VICTORY, 1);

		assertEquals(Optional.empty(), ledger.ended(RUN, EndCause.DEFEATED, 2));
		assertEquals(Optional.empty(), ledger.ended(OTHER, EndCause.DEFEATED, 2), "a Run without presents");
		assertEquals(1, ledger.results().size());
	}

	@Test
	void runsOfSeveralDungeonsDontMix() {
		ledger.update(tally(RUN, "Winter", 1, 2));
		ledger.update(tally(OTHER, "Summer", 3, 4));
		ledger.ended(RUN, EndCause.TIME_UP, 1);

		assertEquals(List.of(tally(OTHER, "Summer", 3, 4)), ledger.active());
		assertEquals(Optional.empty(), ledger.last("Summer"));
	}

	@Test
	void runsLeftByAStopOrCrashAreRecordedAsCancelledAtTheNextStart() {
		ledger.update(tally(RUN, "Winter", 2, 6));
		PresentsLedger loaded = new PresentsLedger(ledger.active(), ledger.results());

		assertEquals(List.of(new PresentsResult(tally(RUN, "Winter", 2, 6), EndCause.CANCELLED, 99)),
				loaded.cancelLeftOver(99));

		assertEquals(EndCause.CANCELLED, loaded.last("Winter").orElseThrow().cause());
		assertEquals(List.of(), loaded.cancelLeftOver(100));
	}

	@Test
	void theOldestRecordsGoOnceThereAreTooMany() {
		for (int i = 0; i < PresentsLedger.MOST_RESULTS + 5; i++) {
			UUID run = new UUID(2, i);
			ledger.update(tally(run, "Winter", 0, 0));
			ledger.ended(run, EndCause.DEFEATED, i);
		}

		assertEquals(PresentsLedger.MOST_RESULTS, ledger.results().size());
		assertEquals(5, ledger.results().getFirst().endedAtMillis());
	}

	@Test
	void theRecordCanBeRead() {
		assertEquals("5 of 16 turned in, 3 still carried (Hard, Time's up)",
				new PresentsResult(tally(RUN, "Winter", 3, 5), EndCause.TIME_UP, 1).describe());
		assertEquals("0 of 16 turned in, 0 still carried (Hard, Cancelled)",
				new PresentsResult(tally(RUN, "Winter", 0, 0), EndCause.CANCELLED, 1).describe());
	}
}
