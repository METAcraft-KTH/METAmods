package se.metacraft.winter_dungeons.core.run;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class KillingBlowTest {
	private final UUID runId = UUID.randomUUID();
	private final Point exit = new Point("minecraft:overworld", 0, 64, 0, 0f, 0f);
	private final ParticipantState playing = new ParticipantState(runId, PlayerMode.SURVIVAL, exit, false);

	@Test
	void participantOfAnActiveRunFallsInsteadOfDying() {
		assertEquals(KillingBlow.FALL, KillingBlow.of(playing, true));
	}

	@Test
	void fallingSetsTheSavedFallenFlagAndKeepsTheRest() {
		assertEquals(new ParticipantState(runId, PlayerMode.SURVIVAL, exit, true), playing.fall());
	}

	@Test
	void alreadyFallenParticipantCannotDieEither() {
		assertEquals(KillingBlow.ALREADY_FALLEN, KillingBlow.of(playing.fall(), true));
	}

	@Test
	void nonParticipantDiesNormally() {
		assertEquals(KillingBlow.DIE, KillingBlow.of(null, false));
	}

	@Test
	void runDataOfAnEndedRunDoesNotProtect() {
		assertEquals(KillingBlow.DIE, KillingBlow.of(playing, false));
	}
}
