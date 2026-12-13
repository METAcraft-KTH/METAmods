package se.metacraft.winter_dungeons.core.queue;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.run.PlayerMode;
import se.metacraft.winter_dungeons.core.setup.ZoneOutline;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

import static se.metacraft.winter_dungeons.core.queue.QueueStatus.Phase.*;
import static org.junit.jupiter.api.Assertions.*;

class QueueCountdownTest {
	private static final int LENGTH = 600; // 30 s

	private final QueueCountdown countdown = new QueueCountdown();
	private final UUID alex = UUID.randomUUID();
	private final UUID sam = UUID.randomUUID();
	private final UUID kim = UUID.randomUUID();

	private static QueuePlayer survival(UUID id) {
		return new QueuePlayer(id, PlayerMode.SURVIVAL);
	}

	private static QueueSnapshot open(QueuePlayer... inZone) {
		return new QueueSnapshot(true, false, List.of(inZone), OptionalInt.empty(), LENGTH);
	}

	private QueueStatus tickTimes(int times, QueueSnapshot snapshot) {
		QueueStatus status = null;
		for (int i = 0; i < times; i++) {
			status = countdown.tick(snapshot);
		}
		return status;
	}

	@Test
	void emptyZoneHasNoCountdown() {
		QueueStatus status = countdown.tick(open());

		assertEquals(EMPTY, status.phase());
		assertEquals(List.of(), status.counted());
	}

	@Test
	void countsDownWhileSomeoneIsInTheZoneAndStartsAtZero() {
		QueueStatus first = countdown.tick(open(survival(alex)));
		assertEquals(COUNTING, first.phase());
		assertEquals(30, first.secondsLeft());
		assertEquals(List.of(alex), first.counted());

		QueueStatus beforeEnd = tickTimes(LENGTH - 2, open(survival(alex)));
		assertEquals(COUNTING, beforeEnd.phase());
		assertEquals(1, beforeEnd.remainingTicks());

		QueueStatus end = countdown.tick(open(survival(alex)));
		assertEquals(START, end.phase());
		assertEquals(List.of(alex), end.counted());
	}

	private static QueueSnapshot unprepared(QueuePlayer... inZone) {
		return new QueueSnapshot(true, false, List.of(inZone), OptionalInt.empty(), LENGTH, false);
	}

	@Test
	void atZeroItWaitsForThePreparationAndThenStartsAtOnce() {
		QueueStatus counting = tickTimes(LENGTH - 1, unprepared(survival(alex)));
		assertEquals(COUNTING, counting.phase());

		QueueStatus waiting = tickTimes(100, unprepared(survival(alex), survival(sam)));
		assertEquals(PREPARING, waiting.phase());
		assertEquals(List.of(alex, sam), waiting.counted());

		assertEquals(START, countdown.tick(open(survival(alex), survival(sam))).phase());
	}

	@Test
	void whileWaitingForThePreparationTheCountdownStillResets() {
		tickTimes(LENGTH + 5, unprepared(survival(alex)));
		countdown.restart();

		QueueStatus status = countdown.tick(open(survival(alex)));

		assertEquals(COUNTING, status.phase());
		assertEquals(30, status.secondsLeft());
	}

	@Test
	void thePreparationDoesntKeepAnEmptyOrBlockedZoneWaiting() {
		tickTimes(LENGTH + 5, unprepared(survival(alex)));
		assertEquals(BLOCKED, countdown.tick(unprepared(
				new QueuePlayer(alex, PlayerMode.SURVIVAL, List.of("minecraft:elytra")))).phase());
		assertEquals(COUNTING, countdown.tick(unprepared(survival(alex))).phase());

		tickTimes(LENGTH + 5, unprepared(survival(alex)));
		assertEquals(EMPTY, countdown.tick(unprepared()).phase());
	}

	@Test
	void playersWaitingForThePreparationSeeTheGreenOutlineAndHearNothingNew() {
		QueueStatus waiting = tickTimes(LENGTH, unprepared(survival(alex)));
		assertEquals(java.util.Optional.of(ZoneOutline.GREEN), ZoneOutline.of(waiting));
		assertEquals(List.of(alex), ZoneOutline.viewers(waiting));

		QueueSounds sounds = new QueueSounds();
		sounds.tick(countdown.tick(unprepared(survival(alex))));
		countdown.restart();
		assertEquals(List.of(), sounds.tick(countdown.tick(open(survival(alex)))));
	}

	@Test
	void creativeAndSpectatorPlayersAreIgnored() {
		QueueStatus status = countdown.tick(open(
				new QueuePlayer(alex, PlayerMode.CREATIVE), new QueuePlayer(sam, PlayerMode.SPECTATOR)));

		assertEquals(EMPTY, status.phase());

		QueueStatus withAdventure = countdown.tick(open(
				new QueuePlayer(alex, PlayerMode.CREATIVE), new QueuePlayer(kim, PlayerMode.ADVENTURE)));
		assertEquals(COUNTING, withAdventure.phase());
		assertEquals(List.of(kim), withAdventure.counted());
	}

	@Test
	void resetsToFullWhenTheZoneEmpties() {
		tickTimes(200, open(survival(alex)));
		countdown.tick(open());

		QueueStatus status = countdown.tick(open(survival(alex)));

		assertEquals(30, status.secondsLeft());
		assertEquals(LENGTH - 1, status.remainingTicks());
	}

	@Test
	void doesNotResetWhenOneOfSeveralLeaves() {
		tickTimes(200, open(survival(alex), survival(sam)));

		QueueStatus status = countdown.tick(open(survival(sam)));

		assertEquals(LENGTH - 201, status.remainingTicks());
		assertEquals(List.of(sam), status.counted());
	}

	@Test
	void switchingToCreativeCountsAsLeaving() {
		tickTimes(200, open(survival(alex)));

		QueueStatus status = countdown.tick(open(new QueuePlayer(alex, PlayerMode.CREATIVE)));

		assertEquals(EMPTY, status.phase());
		assertEquals(LENGTH - 1, countdown.tick(open(survival(alex))).remainingTicks());
	}

	@Test
	void withAMaxTheLastPlayersInAreNotCounted() {
		OptionalInt maxTwo = OptionalInt.of(2);
		countdown.tick(new QueueSnapshot(true, false, List.of(survival(kim)), maxTwo, LENGTH));
		countdown.tick(new QueueSnapshot(true, false, List.of(survival(kim), survival(alex)), maxTwo, LENGTH));

		// Sam arrives last but is listed first by the game: entry order decides, not list order.
		QueueStatus status = countdown.tick(new QueueSnapshot(true, false,
				List.of(survival(sam), survival(alex), survival(kim)), maxTwo, LENGTH));

		assertEquals(List.of(kim, alex), status.counted());
		assertEquals(List.of(sam), status.full());
		assertEquals(3, status.inZone());
	}

	@Test
	void aFullPlayerMovesUpWhenSomeoneCountedLeaves() {
		OptionalInt maxOne = OptionalInt.of(1);
		countdown.tick(new QueueSnapshot(true, false, List.of(survival(alex)), maxOne, LENGTH));
		countdown.tick(new QueueSnapshot(true, false, List.of(survival(alex), survival(sam)), maxOne, LENGTH));

		QueueStatus status = countdown.tick(new QueueSnapshot(true, false, List.of(survival(sam)), maxOne, LENGTH));

		assertEquals(List.of(sam), status.counted());
		assertEquals(List.of(), status.full());
		assertEquals(LENGTH - 3, status.remainingTicks());
	}

	@Test
	void playersStartedAreTheCountedOnesOnly() {
		OptionalInt maxOne = OptionalInt.of(1);
		countdown.tick(new QueueSnapshot(true, false, List.of(survival(alex)), maxOne, LENGTH));
		QueueStatus status = tickTimes(LENGTH - 1,
				new QueueSnapshot(true, false, List.of(survival(alex), survival(sam)), maxOne, LENGTH));

		assertEquals(START, status.phase());
		assertEquals(List.of(alex), status.counted());
	}

	@Test
	void closedDungeonHasNoCountdownAndTellsThePlayersInTheZone() {
		QueueStatus status = countdown.tick(new QueueSnapshot(false, false,
				List.of(survival(alex), new QueuePlayer(sam, PlayerMode.CREATIVE)), OptionalInt.empty(), LENGTH));

		assertEquals(CLOSED, status.phase());
		assertEquals(List.of(alex), status.counted());
	}

	@Test
	void lockedDungeonHasNoCountdownAndRestartsFromFullWhenUnlocked() {
		tickTimes(200, open(survival(alex)));
		QueueStatus locked = countdown.tick(new QueueSnapshot(true, true, List.of(survival(alex)),
				OptionalInt.empty(), LENGTH));
		assertEquals(LOCKED, locked.phase());
		assertEquals(List.of(alex), locked.counted());

		assertEquals(LENGTH - 1, countdown.tick(open(survival(alex))).remainingTicks());
	}

	@Test
	void closingResetsTheCountdown() {
		tickTimes(200, open(survival(alex)));
		countdown.tick(new QueueSnapshot(false, false, List.of(survival(alex)), OptionalInt.empty(), LENGTH));

		assertEquals(LENGTH - 1, countdown.tick(open(survival(alex))).remainingTicks());
	}

	@Test
	void restartGoesBackToFull() {
		tickTimes(200, open(survival(alex)));

		countdown.restart();

		assertEquals(LENGTH - 1, countdown.tick(open(survival(alex))).remainingTicks());
	}

	@Test
	void afterAStartTheNextCountdownIsFull() {
		tickTimes(LENGTH, open(survival(alex)));

		assertEquals(LENGTH - 1, countdown.tick(open(survival(sam))).remainingTicks());
	}

	@Test
	void clicksOnEachNewSecondOfTheLastFive() {
		List<Integer> clicks = new ArrayList<>();
		for (int i = 0; i < LENGTH; i++) {
			QueueStatus status = countdown.tick(open(survival(alex)));
			if (status.click()) {
				clicks.add(status.secondsLeft());
			}
		}

		assertEquals(List.of(5, 4, 3, 2, 1), clicks);
	}

	@Test
	void finalSecondsAreTheLastFive() {
		QueueStatus sixLeft = tickTimes(LENGTH - 101, open(survival(alex)));
		assertEquals(6, sixLeft.secondsLeft());
		assertFalse(sixLeft.finalSeconds());

		QueueStatus fiveLeft = countdown.tick(open(survival(alex)));
		assertEquals(5, fiveLeft.secondsLeft());
		assertTrue(fiveLeft.finalSeconds());
	}

	private static QueuePlayer carrying(UUID id, String... restricted) {
		return new QueuePlayer(id, PlayerMode.SURVIVAL, List.of(restricted));
	}

	@Test
	void noCountdownWhileSomeoneCarriesRestrictedItems() {
		QueueStatus status = countdown.tick(open(survival(alex), carrying(sam, "minecraft:ender_pearl")));

		assertEquals(BLOCKED, status.phase());
		assertEquals(List.of(alex, sam), status.counted());
		assertEquals(List.of(sam), status.blockers());
	}

	@Test
	void aRestrictedItemAppearingResetsTheCountdownToFull() {
		tickTimes(200, open(survival(alex)));

		// Alex picks up an ender pearl, then drops it again.
		assertEquals(BLOCKED, countdown.tick(open(carrying(alex, "minecraft:ender_pearl"))).phase());
		QueueStatus status = countdown.tick(open(survival(alex)));

		assertEquals(COUNTING, status.phase());
		assertEquals(LENGTH - 1, status.remainingTicks());
	}

	@Test
	void aCarrierWalkingInResetsTheCountdownToFull() {
		tickTimes(200, open(survival(alex)));

		countdown.tick(open(survival(alex), carrying(sam, "minecraft:elytra")));
		QueueStatus afterSamLeaves = countdown.tick(open(survival(alex)));

		assertEquals(LENGTH - 1, afterSamLeaves.remainingTicks());
	}

	@Test
	void blockersAreListedInEntryOrder() {
		countdown.tick(open(survival(kim)));
		countdown.tick(open(survival(kim), survival(alex)));

		QueueStatus status = countdown.tick(open(
				carrying(alex, "minecraft:elytra"), survival(sam), carrying(kim, "minecraft:totem_of_undying")));

		assertEquals(List.of(kim, alex), status.blockers());
	}

	@Test
	void creativeAndSpectatorPlayersAreNotChecked() {
		QueueStatus status = countdown.tick(open(survival(alex),
				new QueuePlayer(sam, PlayerMode.CREATIVE, List.of("minecraft:elytra")),
				new QueuePlayer(kim, PlayerMode.SPECTATOR, List.of("minecraft:elytra"))));

		assertEquals(COUNTING, status.phase());
		assertEquals(List.of(), status.blockers());
	}

	@Test
	void playersBeyondTheMaxAreNotChecked() {
		OptionalInt maxOne = OptionalInt.of(1);
		countdown.tick(new QueueSnapshot(true, false, List.of(survival(alex)), maxOne, LENGTH));

		QueueStatus status = countdown.tick(new QueueSnapshot(true, false,
				List.of(survival(alex), carrying(sam, "minecraft:elytra")), maxOne, LENGTH));

		assertEquals(COUNTING, status.phase());
		assertEquals(List.of(sam), status.full());
		assertEquals(LENGTH - 2, status.remainingTicks());
	}

	@Test
	void restrictedItemsDontMatterWhileClosedOrLocked() {
		QueueStatus closed = countdown.tick(new QueueSnapshot(false, false,
				List.of(carrying(alex, "minecraft:elytra")), OptionalInt.empty(), LENGTH));
		QueueStatus locked = countdown.tick(new QueueSnapshot(true, true,
				List.of(carrying(alex, "minecraft:elytra")), OptionalInt.empty(), LENGTH));

		assertEquals(CLOSED, closed.phase());
		assertEquals(LOCKED, locked.phase());
	}
}
