package se.metacraft.winter_dungeons.core.run;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RestartCancelsTest {
	private static final Point EXIT = new Point("minecraft:overworld", -10, 64, -10, 0f, 0f);

	private final UUID runId = UUID.randomUUID();
	private final UUID alex = UUID.randomUUID();
	private final UUID sam = UUID.randomUUID();
	private final LeftOverRun winterRun = new LeftOverRun(runId, "Winter", List.of(alex, sam));
	private final Runs runs = new Runs(UUID::randomUUID);
	private final RestartCancels cancels = new RestartCancels();

	private ParticipantState inRun() {
		return new ParticipantState(runId, PlayerMode.SURVIVAL, EXIT, false);
	}

	@Test
	void runLeftActiveByAStopIsCancelledAtStartupAndItsDungeonStaysUnlocked() {
		List<LeftOverRun> cancelled = cancels.cancelAtStartup(List.of(winterRun));

		assertEquals(List.of(winterRun), cancelled);
		assertEquals(Map.of(runId, Set.of(alex, sam)), cancels.pending());
		assertFalse(runs.isLocked("Winter"));
	}

	@Test
	void participantsOfACancelledRunAreSentOutWithTheRestartNoticeOnLogin() {
		cancels.cancelAtStartup(List.of(winterRun));

		assertEquals(Reconnect.SEND_OUT_RESTART_CANCELLED, Reconnect.of(alex, inRun(), runs, cancels));
		assertEquals(Reconnect.SEND_OUT_RESTART_CANCELLED, Reconnect.of(sam, inRun().fall(), runs, cancels));
	}

	@Test
	void theNoticeIsGivenOncePerParticipant() {
		cancels.cancelAtStartup(List.of(winterRun));

		cancels.sentOut(runId, alex);

		assertFalse(cancels.isPending(runId, alex));
		assertTrue(cancels.isPending(runId, sam));
	}

	@Test
	void aRunIsForgottenOnceEveryParticipantIsOut() {
		cancels.cancelAtStartup(List.of(winterRun));

		cancels.sentOut(runId, alex);
		cancels.sentOut(runId, sam);

		assertEquals(Map.of(), cancels.pending());
	}

	@Test
	void pendingNoticesSurviveAnotherRestart() {
		cancels.cancelAtStartup(List.of(winterRun));
		cancels.sentOut(runId, alex);

		RestartCancels reloaded = new RestartCancels(cancels.pending());

		assertEquals(Map.of(runId, Set.of(sam)), reloaded.pending());
		assertEquals(Reconnect.SEND_OUT_RESTART_CANCELLED, Reconnect.of(sam, inRun(), runs, reloaded));
	}
}
