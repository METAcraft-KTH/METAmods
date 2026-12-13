package se.metacraft.winter_dungeons.core.setup;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.queue.QueueStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ZoneOutlineTest {
	private static final UUID ALEX = UUID.randomUUID();

	private static QueueStatus status(QueueStatus.Phase phase) {
		return new QueueStatus(phase, List.of(ALEX), List.of(), 0);
	}

	@Test
	void closedDungeonShowsNoOutline() {
		assertEquals(Optional.empty(), ZoneOutline.of(status(QueueStatus.Phase.CLOSED)));
	}

	@Test
	void blockedCountdownTurnsTheOutlineRed() {
		QueueStatus blocked = new QueueStatus(QueueStatus.Phase.BLOCKED, List.of(ALEX), List.of(), 0, List.of(ALEX));
		assertEquals(Optional.of(ZoneOutline.RED), ZoneOutline.of(blocked));
	}

	@Test
	void outlineIsGreenWhileCountingLockedOrFull() {
		UUID steve = UUID.randomUUID();
		assertEquals(Optional.of(ZoneOutline.GREEN), ZoneOutline.of(status(QueueStatus.Phase.COUNTING)));
		assertEquals(Optional.of(ZoneOutline.GREEN), ZoneOutline.of(status(QueueStatus.Phase.LOCKED)));
		QueueStatus full = new QueueStatus(QueueStatus.Phase.COUNTING, List.of(ALEX), List.of(steve), 100);
		assertEquals(Optional.of(ZoneOutline.GREEN), ZoneOutline.of(full));
	}

	@Test
	void noOutlineOnTheTickTheRunStarts() {
		// The counted players are being teleported to the Start Point.
		assertEquals(Optional.empty(), ZoneOutline.of(status(QueueStatus.Phase.START)));
	}

	@Test
	void everyoneCountedOrWaitingInTheFullZoneSeesIt() {
		UUID steve = UUID.randomUUID();
		UUID noor = UUID.randomUUID();
		QueueStatus blocked = new QueueStatus(QueueStatus.Phase.BLOCKED, List.of(ALEX, steve), List.of(noor), 0,
				List.of(steve));
		assertEquals(List.of(ALEX, steve, noor), ZoneOutline.viewers(blocked));
	}
}
