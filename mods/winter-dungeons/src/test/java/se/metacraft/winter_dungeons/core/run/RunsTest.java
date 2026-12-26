package se.metacraft.winter_dungeons.core.run;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.config.DifficultySettings;
import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.util.Clock;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RunsTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private static final long MINUTE = 60 * 20;

	private final UUID runId = UUID.randomUUID();
	private final Runs runs = new Runs(() -> runId);
	private final DungeonsConfig config = DungeonsConfig.defaults();
	private final UUID alex = UUID.randomUUID();
	private final UUID sam = UUID.randomUUID();
	private final Dungeon winter = completeDungeon("Winter");

	/** The fields above may throw. */
	RunsTest() throws DungeonException {
	}

	private static Dungeon completeDungeon(String name) throws DungeonException {
		Dungeon dungeon = new Dungeon(name);
		dungeon.setQueuePos1(new BlockLocation(OVERWORLD, 0, 64, 0));
		dungeon.setQueuePos2(new BlockLocation(OVERWORLD, 4, 66, 4));
		dungeon.setStart(new Point(OVERWORLD, 100, 64, 100, 90f, 0f));
		dungeon.setExit(new Point(OVERWORLD, -10, 64, -10, 0f, 0f));
		dungeon.setBoard(new BlockLocation(OVERWORLD, 2, 64, -2));
		dungeon.setBossPoint("start", new Point(OVERWORLD, 110, 64, 110, 0f, 0f));
		dungeon.open();
		return dungeon;
	}

	@Test
	void startingARunLocksTheDungeon() {
		assertFalse(runs.isLocked("Winter"));

		Run run = runs.start(winter, Difficulty.EASY, List.of(alex, sam), config, 1000, 5_000L);

		assertEquals(runId, run.id());
		assertEquals("Winter", run.dungeonName());
		assertEquals(Difficulty.EASY, run.difficulty());
		assertEquals(List.of(alex, sam), run.participants());
		assertEquals(5_000L, run.startedAtMillis());
		assertTrue(runs.isLocked("Winter"));
		assertTrue(runs.isLocked("winter"));
		assertEquals(run, runs.active("WINTER").orElseThrow());
		assertTrue(runs.isActive(runId));
	}

	@Test
	void everyDifficultyHasTheSameTimeByDefault() {
		for (Difficulty difficulty : Difficulty.values()) {
			Run run = new Runs(UUID::randomUUID).start(winter, difficulty, List.of(alex), config, 0, 0);
			assertEquals(60 * MINUTE, run.timeLimitTicks());
		}
	}

	@Test
	void timeLimitIsBaseTimeTimesTheDifficultyMultiplier() {
		DungeonsConfig shorter = new DungeonsConfig(30, 0.5,
				java.util.Map.of(Difficulty.HARD, new DifficultySettings(2, 1.5, 2, 0.7)), config.boss(), config.spectatorMode());
		// 60 min x 0.7 = 42:00
		assertEquals("42:00", Clock.format(
				runs.start(winter, Difficulty.HARD, List.of(alex), shorter, 0, 0).timeLimitTicks()));
	}

	@Test
	void eachPlayerAfterTheFirstTakesTenMinutesOffDownToThirty() throws DungeonException {
		winter.setBaseTimeMinutes(60);
		int[] expected = {60, 50, 40, 30, 30, 30};
		for (int players = 1; players <= expected.length; players++) {
			assertEquals(expected[players - 1] * MINUTE, Runs.timeLimitTicks(winter, Difficulty.EASY, config, players),
					players + " players");
		}
		java.util.List<UUID> three = List.of(alex, new UUID(5, 5), new UUID(6, 6));
		assertEquals(40 * MINUTE, new Runs(UUID::randomUUID).start(winter, Difficulty.EASY, three, config, 0, 0)
				.timeLimitTicks());
	}

	@Test
	void aBaseTimeBelowThirtyIsNeverCutByThePartySize() throws DungeonException {
		winter.setBaseTimeMinutes(20);
		assertEquals(20 * MINUTE, Runs.timeLimitTicks(winter, Difficulty.EASY, config, 4));
		winter.setBaseTimeMinutes(35);
		assertEquals(30 * MINUTE, Runs.timeLimitTicks(winter, Difficulty.EASY, config, 2));
	}

	@Test
	void remainingTimeCountsDownFromTheStart() {
		Run run = runs.start(winter, Difficulty.EASY, List.of(alex), config, 1000, 0);

		assertEquals(60 * MINUTE, run.remainingTicks(1000));
		assertEquals(60 * MINUTE - 200, run.remainingTicks(1200));
		assertEquals("59:50", Clock.format(run.remainingTicks(1200)));
	}

	@Test
	void runEndsWithTimesUpWhenTheTimerReachesZeroAndUnlocks() {
		Run run = runs.start(winter, Difficulty.EASY, List.of(alex), config, 1000, 0);

		assertEquals(List.of(), runs.tick(1000 + 60 * MINUTE - 1));
		assertTrue(runs.isLocked("Winter"));

		List<RunEnd> ended = runs.tick(1000 + 60 * MINUTE);

		assertEquals(List.of(new RunEnd(run, EndCause.TIME_UP, 60 * MINUTE)), ended);
		assertFalse(runs.isLocked("Winter"));
		assertFalse(runs.isActive(runId));
		assertEquals(List.of(), runs.all());
	}

	@Test
	void aLockedDungeonCannotStartAnotherRun() {
		runs.start(winter, Difficulty.EASY, List.of(alex), config, 0, 0);

		assertThrows(IllegalStateException.class,
				() -> runs.start(winter, Difficulty.EASY, List.of(sam), config, 1, 0));
	}

	@Test
	void aRunNeedsParticipants() {
		assertThrows(IllegalArgumentException.class,
				() -> runs.start(winter, Difficulty.EASY, List.of(), config, 0, 0));
	}

	@Test
	void setupChangesDuringARunOnlyAffectTheNextRun() throws DungeonException {
		Run run = runs.start(winter, Difficulty.EASY, List.of(alex), config, 0, 0);
		Point oldExit = winter.exit();

		winter.setExit(new Point(OVERWORLD, 1, 2, 3, 0f, 0f));
		winter.setStart(new Point(OVERWORLD, 4, 5, 6, 0f, 0f));
		winter.setBaseTimeMinutes(5);

		assertEquals(oldExit, run.exit());
		assertEquals(new Point(OVERWORLD, 100, 64, 100, 90f, 0f), run.start());
		assertEquals(60 * MINUTE, run.timeLimitTicks());
		runs.tick(60 * MINUTE);

		Run next = runs.start(winter, Difficulty.EASY, List.of(alex), config, 65 * MINUTE, 0);
		assertEquals(new Point(OVERWORLD, 1, 2, 3, 0f, 0f), next.exit());
		assertEquals(5 * MINUTE, next.timeLimitTicks());
	}

	@Test
	void runsOfDifferentDungeonsAreIndependent() throws DungeonException {
		Runs many = new Runs(UUID::randomUUID);
		Dungeon desert = completeDungeon("Desert");
		desert.setBaseTimeMinutes(5);
		Run winterRun = many.start(winter, Difficulty.EASY, List.of(alex), config, 0, 0);
		Run desertRun = many.start(desert, Difficulty.EASY, List.of(sam), config, 0, 0);

		assertEquals(List.of(new RunEnd(desertRun, EndCause.TIME_UP, 5 * MINUTE)), many.tick(5 * MINUTE));
		assertTrue(many.isLocked("Winter"));
		assertEquals(List.of(winterRun), many.all());
	}

	@Test
	void findsTheRunAPlayerIsIn() {
		Run run = runs.start(winter, Difficulty.EASY, List.of(alex), config, 0, 0);

		assertEquals(run, runs.runOf(alex).orElseThrow());
		assertTrue(runs.runOf(sam).isEmpty());
	}

	@Test
	void endingARunByIdReportsItsCauseAndElapsedTime() {
		Run run = runs.start(winter, Difficulty.EASY, List.of(alex), config, 100, 0);

		RunEnd end = runs.end(runId, EndCause.CANCELLED, 400).orElseThrow();

		assertEquals(new RunEnd(run, EndCause.CANCELLED, 300), end);
		assertFalse(runs.isLocked("Winter"));
		assertTrue(runs.end(runId, EndCause.CANCELLED, 500).isEmpty());
	}

	@Test
	void currentRunsBossDyingEndsItAsAVictory() {
		Run run = runs.start(winter, Difficulty.HARD, List.of(alex), config, 100, 0);

		RunEnd end = runs.bossDied(Set.of(RunMobTag.MARK, RunMobTag.of(runId), RunMobTag.BOSS), 100 + 7560).orElseThrow();

		assertEquals(new RunEnd(run, EndCause.VICTORY, 7560), end);
		assertEquals("6:18", Clock.format(end.elapsedTicks()));
		assertFalse(runs.isLocked("Winter"));
	}

	@Test
	void ordinaryRunMobDyingEndsNothing() {
		runs.start(winter, Difficulty.EASY, List.of(alex), config, 0, 0);

		assertTrue(runs.bossDied(Set.of(RunMobTag.MARK, RunMobTag.of(runId)), 50).isEmpty());
		assertTrue(runs.isLocked("Winter"));
	}

	@Test
	void bossOfAnEndedRunEndsNothing() {
		runs.start(winter, Difficulty.EASY, List.of(alex), config, 0, 0);
		UUID oldRun = UUID.randomUUID();

		assertTrue(runs.bossDied(Set.of(RunMobTag.MARK, RunMobTag.of(oldRun), RunMobTag.BOSS), 50).isEmpty());
		// A released Boss has lost its Run tag.
		assertTrue(runs.bossDied(Set.of(RunMobTag.MARK, RunMobTag.BOSS), 50).isEmpty());
		assertTrue(runs.isLocked("Winter"));
	}

	@Test
	void bossDyingTwiceEndsTheRunOnce() {
		runs.start(winter, Difficulty.EASY, List.of(alex), config, 0, 0);
		Set<String> boss = Set.of(RunMobTag.MARK, RunMobTag.of(runId), RunMobTag.BOSS);
		runs.bossDied(boss, 50);

		assertTrue(runs.bossDied(boss, 60).isEmpty());
	}
	@Test
	void runEndsDefeatedWhenEveryoneFell() {
		Run run = runs.start(winter, Difficulty.HARD, List.of(alex, sam), config, 100, 0);
		Party everyoneFell = new Party(List.of(
				ParticipantStatus.fallen(alex), ParticipantStatus.fallen(sam)));

		RunEnd end = runs.defeatIfNoneLiving(runId, everyoneFell, 100 + 3000).orElseThrow();

		assertEquals(new RunEnd(run, EndCause.DEFEATED, 3000), end);
		assertFalse(runs.isLocked("Winter"));
	}

	@Test
	void runGoesOnWhileOneParticipantIsLiving() {
		runs.start(winter, Difficulty.EASY, List.of(alex, sam), config, 0, 0);
		Party samLiving = new Party(List.of(ParticipantStatus.fallen(alex), ParticipantStatus.living(sam)));

		assertTrue(runs.defeatIfNoneLiving(runId, samLiving, 50).isEmpty());
		assertTrue(runs.isLocked("Winter"));
	}

	@Test
	void runEndsDefeatedWhenTheOnlyLivingParticipantIsOffline() {
		Run run = runs.start(winter, Difficulty.EASY, List.of(alex, sam), config, 0, 0);
		Party samOffline = new Party(List.of(ParticipantStatus.fallen(alex), ParticipantStatus.offline(sam)));

		assertEquals(EndCause.DEFEATED, runs.defeatIfNoneLiving(runId, samOffline, 50).orElseThrow().cause());
	}

	@Test
	void defeatOfAnEndedRunEndsNothing() {
		runs.start(winter, Difficulty.EASY, List.of(alex), config, 0, 0);
		Party alexFell = new Party(List.of(ParticipantStatus.fallen(alex)));
		runs.defeatIfNoneLiving(runId, alexFell, 50);

		assertTrue(runs.defeatIfNoneLiving(runId, alexFell, 60).isEmpty());
	}

	@Test
	void adminStopEndsTheRunAsCancelledAndUnlocks() throws DungeonException {
		Run run = runs.start(winter, Difficulty.EASY, List.of(alex, sam), config, 1000, 0);

		RunEnd end = runs.stop("winter", 1600);

		assertEquals(new RunEnd(run, EndCause.CANCELLED, 600), end);
		assertFalse(runs.isLocked("Winter"));
	}

	@Test
	void stopIsRefusedWithoutAnActiveRun() {
		DungeonException refused = assertThrows(DungeonException.class, () -> runs.stop("Winter", 0));

		assertEquals("Winter has no active Run", refused.getMessage());
	}

	@Test
	void aFallingBossKeepsTheRunFromBeingLost() {
		runs.start(winter, Difficulty.EASY, List.of(alex), config, 0, 0);
		runs.bossFalling(runId, 60 * MINUTE - 10);

		assertTrue(runs.tick(60 * MINUTE + 5).isEmpty(), "the timer ran out during the death animation");
		Party everyoneFell = new Party(List.of(new ParticipantStatus(alex, true, true)));
		assertTrue(runs.defeatIfNoneLiving(runId, everyoneFell, 60 * MINUTE + 6).isEmpty());

		RunEnd end = runs.bossDied(Set.of(RunMobTag.of(runId), RunMobTag.BOSS), 60 * MINUTE + 70).orElseThrow();
		assertEquals(EndCause.VICTORY, end.cause());
		assertEquals(60 * MINUTE - 10, end.elapsedTicks(), "the time is the killing blow's");
	}

	@Test
	void aFallenBossThatNeverFinishesDyingIsStillAVictory() {
		runs.start(winter, Difficulty.EASY, List.of(alex), config, 0, 0);
		runs.bossFalling(runId, 1000);

		assertTrue(runs.tick(1000 + Runs.BOSS_FALL_LIMIT_TICKS).isEmpty());
		RunEnd end = runs.tick(1001 + Runs.BOSS_FALL_LIMIT_TICKS).getFirst();
		assertEquals(EndCause.VICTORY, end.cause());
		assertEquals(1000, end.elapsedTicks());
		assertFalse(runs.isLocked("Winter"));
	}

	@Test
	void stoppingARunWhileItsBossFallsStillCancelsIt() throws DungeonException {
		runs.start(winter, Difficulty.EASY, List.of(alex), config, 0, 0);
		runs.bossFalling(runId, 1000);

		assertEquals(EndCause.CANCELLED, runs.stop("Winter", 1010).cause());
	}

	@Test
	void aRunWithALootCeremonyStaysOpenUntilItIsOver() {
		Run run = runs.start(winter, Difficulty.EASY, List.of(alex), config, 0, 0);
		Set<String> boss = Set.of(RunMobTag.of(runId), RunMobTag.BOSS);
		runs.bossFalling(runId, 1000);
		assertEquals(run, runs.runOfBoss(boss).orElseThrow());
		assertTrue(runs.runOfBoss(Set.of(RunMobTag.of(runId))).isEmpty());

		assertFalse(runs.isBossGone(runId, 1000 + Runs.BOSS_FALL_LIMIT_TICKS));
		assertTrue(runs.isBossGone(runId, 1001 + Runs.BOSS_FALL_LIMIT_TICKS));

		assertEquals(1000, runs.startLooting(run, 1080), "the killing blow's time");
		assertFalse(runs.isBossGone(runId, 1001 + Runs.BOSS_FALL_LIMIT_TICKS));

		assertTrue(runs.isLooting(runId));
		assertTrue(runs.tick(60 * MINUTE).isEmpty());
		assertTrue(runs.defeatIfNoneLiving(runId, new Party(List.of(ParticipantStatus.fallen(alex))), 2000).isEmpty());
		assertTrue(runs.isLocked("Winter"));
		RunEnd end = runs.end(runId, EndCause.VICTORY, 3000).orElseThrow();
		assertEquals(1000, end.elapsedTicks());
		assertFalse(runs.isLooting(runId));
	}
}
