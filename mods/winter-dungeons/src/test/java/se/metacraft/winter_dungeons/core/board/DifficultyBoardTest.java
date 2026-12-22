package se.metacraft.winter_dungeons.core.board;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.queue.QueueCountdown;
import se.metacraft.winter_dungeons.core.queue.QueuePlayer;
import se.metacraft.winter_dungeons.core.queue.QueueSnapshot;
import se.metacraft.winter_dungeons.core.run.PlayerMode;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DifficultyBoardTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private static final int LENGTH = 600; // 30 s

	private final DifficultyBoard board = new DifficultyBoard();
	private final Dungeon winter = openDungeon();
	private final BoardUse alexInZone = new BoardUse("Alex", false, true);

	/** The fields above may throw. */
	DifficultyBoardTest() throws DungeonException {
	}

	private static Dungeon openDungeon() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setQueuePos1(new BlockLocation(OVERWORLD, 0, 64, 0));
		winter.setQueuePos2(new BlockLocation(OVERWORLD, 4, 66, 4));
		winter.setStart(new Point(OVERWORLD, 100, 64, 100, 0f, 0f));
		winter.setExit(new Point(OVERWORLD, -10, 64, -10, 0f, 0f));
		winter.setBoard(new BlockLocation(OVERWORLD, 2, 64, -2));
		winter.setBossPoint("start", new Point(OVERWORLD, 110, 64, 110, 0f, 0f));
		winter.open();
		return winter;
	}

	@Test
	void defaultDifficultyIsNormal() {
		assertEquals(Difficulty.EASY, board.selected());
	}

	@Test
	void aPlayerInTheQueueZoneOfAnOpenUnlockedDungeonMayUseIt() {
		assertEquals(Optional.empty(), board.refusal(winter, alexInZone));
	}

	private Optional<String> refusalText(BoardUse use) {
		return board.refusal(winter, use).map(refusal -> refusal.text(winter.name()));
	}

	@Test
	void fromOutsideTheZoneItIsRefused() {
		assertEquals(Optional.of("Stand in the Queue Zone to choose a difficulty"),
				refusalText(new BoardUse("Alex", false, false)));
	}

	@Test
	void whileLockedItIsRefused() {
		assertEquals(Optional.of("Winter in progress – choose difficulty when it ends"),
				refusalText(new BoardUse("Alex", true, false)));
	}

	@Test
	void changingTheDifficultyBroadcastsAndRestartsTheCountdown() {
		QueueCountdown countdown = new QueueCountdown();
		UUID alex = UUID.randomUUID();
		QueueSnapshot zone = new QueueSnapshot(true, false, List.of(new QueuePlayer(alex, PlayerMode.SURVIVAL)),
				OptionalInt.empty(), LENGTH);
		for (int i = 0; i < 200; i++) {
			countdown.tick(zone);
		}
		assertEquals(20, countdown.tick(zone).secondsLeft());

		Optional<DifficultyChange> change = board.choose(winter, alexInZone, Difficulty.HARD, countdown, 1000);

		assertEquals("Alex set difficulty to Hard – countdown restarted", change.orElseThrow().text());
		assertEquals(Difficulty.HARD, board.selected());
		assertEquals(30, countdown.tick(zone).secondsLeft());
	}

	@Test
	void choosingTheSelectedDifficultyAgainChangesNothing() {
		QueueCountdown countdown = new QueueCountdown();
		UUID alex = UUID.randomUUID();
		QueueSnapshot zone = new QueueSnapshot(true, false, List.of(new QueuePlayer(alex, PlayerMode.SURVIVAL)),
				OptionalInt.empty(), LENGTH);
		for (int i = 0; i < 200; i++) {
			countdown.tick(zone);
		}

		assertEquals(Optional.empty(), board.choose(winter, alexInZone, Difficulty.EASY, countdown, 1000));
		assertEquals(20, countdown.tick(zone).secondsLeft());
	}

	@Test
	void aRefusedPlayerCantChangeIt() {
		Optional<DifficultyChange> change = board.choose(winter, new BoardUse("Alex", false, false),
				Difficulty.HARD, new QueueCountdown(), 1000);

		assertEquals(Optional.empty(), change);
		assertEquals(Difficulty.EASY, board.selected());
	}

	@Test
	void theChangeIsAnnouncedToTheZoneForThreeSeconds() {
		board.choose(winter, alexInZone, Difficulty.NORMAL, new QueueCountdown(), 1000);

		assertEquals("Alex set difficulty to Normal – countdown restarted",
				board.announcement(1000).orElseThrow().text());
		assertTrue(board.announcement(1059).isPresent());
		assertEquals(Optional.empty(), board.announcement(1060));
	}

	@Test
	void selectionGoesBackToNormalWhenARunEnds() {
		board.choose(winter, alexInZone, Difficulty.HARD, new QueueCountdown(), 1000);

		board.runEnded();

		assertEquals(Difficulty.EASY, board.selected());
		assertEquals(Optional.empty(), board.announcement(1001));
	}

	@Test
	void spectatingIsOnUntilThePartyTurnsItOffForOneRun() {
		assertTrue(board.spectatorsAllowed());

		assertTrue(board.toggleSpectators(winter, alexInZone));
		assertFalse(board.toggleSpectators(winter, new BoardUse("Sam", true, false)));
		assertFalse(board.spectatorsAllowed());

		board.runEnded();
		assertTrue(board.spectatorsAllowed());
	}

	@Test
	void whileClosedItIsRefused() {
		winter.close();

		assertEquals(Optional.of("Winter is closed"), refusalText(alexInZone));
	}
}
