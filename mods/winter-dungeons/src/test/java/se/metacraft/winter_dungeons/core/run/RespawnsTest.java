package se.metacraft.winter_dungeons.core.run;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RespawnsTest {
	private final UUID sam = UUID.randomUUID();
	private final UUID alex = UUID.randomUUID();
	private final Respawns respawns = new Respawns();
	private final Party alexLiving = new Party(List.of(ParticipantStatus.fallen(sam), ParticipantStatus.living(alex)));

	@Test
	void notDueBeforeThirtySeconds() {
		respawns.fell(sam, 100);
		assertFalse(respawns.due(sam, alexLiving, 100 + Respawns.DELAY_TICKS - 1));
		assertEquals(1, respawns.remainingTicks(sam, 100 + Respawns.DELAY_TICKS - 1));
	}

	@Test
	void dueAfterThirtySecondsWhileSomebodyElseIsLiving() {
		respawns.fell(sam, 100);
		assertTrue(respawns.due(sam, alexLiving, 100 + Respawns.DELAY_TICKS));
	}

	@Test
	void notDueWhenNobodyElseIsLiving() {
		respawns.fell(sam, 100);
		Party allFallen = new Party(List.of(ParticipantStatus.fallen(sam), ParticipantStatus.fallen(alex)));
		Party alexOffline = new Party(List.of(ParticipantStatus.fallen(sam), ParticipantStatus.offline(alex)));
		assertFalse(respawns.due(sam, allFallen, 100 + Respawns.DELAY_TICKS));
		assertFalse(respawns.due(sam, alexOffline, 100 + Respawns.DELAY_TICKS));
	}

	@Test
	void unknownPlayerStartsCountingWhenFirstAsked() {
		assertEquals(Respawns.DELAY_TICKS, respawns.remainingTicks(sam, 500));
		assertTrue(respawns.due(sam, alexLiving, 500 + Respawns.DELAY_TICKS));
	}

	@Test
	void fallingAgainRestartsTheTimer() {
		respawns.fell(sam, 100);
		respawns.forget(sam);
		respawns.fell(sam, 1000);
		assertFalse(respawns.due(sam, alexLiving, 100 + Respawns.DELAY_TICKS));
	}
}
