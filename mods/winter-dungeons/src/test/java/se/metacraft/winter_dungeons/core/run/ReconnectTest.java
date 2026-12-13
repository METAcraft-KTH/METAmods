package se.metacraft.winter_dungeons.core.run;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ReconnectTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private static final Point EXIT = new Point(OVERWORLD, -10, 64, -10, 0f, 0f);

	private final UUID runId = UUID.randomUUID();
	private final Runs runs = new Runs(() -> runId);
	private final RestartCancels cancels = new RestartCancels();
	private final UUID alex = UUID.randomUUID();
	private final UUID sam = UUID.randomUUID();

	private static Dungeon winter() throws DungeonException {
		Dungeon dungeon = new Dungeon("Winter");
		dungeon.setQueuePos1(new BlockLocation(OVERWORLD, 0, 64, 0));
		dungeon.setQueuePos2(new BlockLocation(OVERWORLD, 4, 66, 4));
		dungeon.setStart(new Point(OVERWORLD, 100, 64, 100, 90f, 0f));
		dungeon.setExit(EXIT);
		dungeon.setBoard(new BlockLocation(OVERWORLD, 2, 64, -2));
		dungeon.setBossPoint("start", new Point(OVERWORLD, 110, 64, 110, 0f, 0f));
		dungeon.open();
		return dungeon;
	}

	private Run startRun() throws DungeonException {
		return runs.start(winter(), Difficulty.EASY, List.of(alex, sam), DungeonsConfig.defaults(), 0, 0);
	}

	private ParticipantState inRun(UUID run) {
		return new ParticipantState(run, PlayerMode.SURVIVAL, EXIT, false);
	}

	@Test
	void playerWithoutRunDataIsNotInARun() {
		assertEquals(Reconnect.NOT_IN_A_RUN, Reconnect.of(alex, null, runs, cancels));
	}

	@Test
	void livingParticipantOfTheActiveRunKeepsPlaying() throws DungeonException {
		Run run = startRun();

		assertEquals(Reconnect.CONTINUE, Reconnect.of(alex, inRun(run.id()), runs, cancels));
	}

	@Test
	void fallenParticipantOfTheActiveRunSpectatesAgain() throws DungeonException {
		Run run = startRun();

		assertEquals(Reconnect.SPECTATE_AGAIN, Reconnect.of(alex, inRun(run.id()).fall(), runs, cancels));
	}

	@Test
	void participantWhoseRunEndedWhileOfflineIsSentOut() throws DungeonException {
		Run run = startRun();
		runs.tick(run.timeLimitTicks());

		assertEquals(Reconnect.SEND_OUT, Reconnect.of(alex, inRun(run.id()), runs, cancels));
		assertEquals(Reconnect.SEND_OUT, Reconnect.of(sam, inRun(run.id()).fall(), runs, cancels));
	}

	@Test
	void participantOfflineDuringAnAdminStopIsToldOnLogin() throws DungeonException {
		Run run = startRun();
		RunEnd end = runs.stop("Winter", 100);
		cancels.adminStopped(end.run().id(), new Party(List.of(ParticipantStatus.offline(alex), ParticipantStatus.living(sam))));

		assertEquals(Reconnect.SEND_OUT_ADMIN_CANCELLED, Reconnect.of(alex, inRun(run.id()), runs, cancels));
		assertFalse(cancels.isPending(run.id(), alex), "not the restart notice");
	}

	@Test
	void adminStopNoticeSurvivesARestartAndIsGivenOnce() throws DungeonException {
		Run run = startRun();
		runs.stop("Winter", 100);
		cancels.adminStopped(run.id(), new Party(List.of(ParticipantStatus.offline(alex), ParticipantStatus.offline(sam))));

		RestartCancels reloaded = new RestartCancels(cancels.pending(), cancels.adminPending());
		reloaded.sentOut(run.id(), alex);

		assertEquals(Reconnect.SEND_OUT, Reconnect.of(alex, inRun(run.id()), runs, reloaded));
		assertEquals(Reconnect.SEND_OUT_ADMIN_CANCELLED, Reconnect.of(sam, inRun(run.id()).fall(), runs, reloaded));
	}

	@Test
	void runEndingAnotherWayWhileOfflineSendsOutWithoutANotice() throws DungeonException {
		Run run = startRun();
		runs.end(run.id(), EndCause.DEFEATED, 100);

		assertEquals(Reconnect.SEND_OUT, Reconnect.of(alex, inRun(run.id()), runs, cancels));
	}
}
