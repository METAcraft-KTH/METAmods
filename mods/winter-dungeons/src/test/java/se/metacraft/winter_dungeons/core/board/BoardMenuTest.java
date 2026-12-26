package se.metacraft.winter_dungeons.core.board;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.*;

class BoardMenuTest {
	private final Dungeon winter = new Dungeon("Winter");
	private final DungeonsConfig config = DungeonsConfig.defaults();

	@Test
	void titleNamesTheDungeon() {
		assertEquals("Choose Difficulty – Winter",
				BoardMenu.of(winter, Difficulty.EASY, true, config, List.of()).title());
	}

	@Test
	void woolForEachDifficultyIsCentredInTheMiddleRow() {
		BoardMenu menu = BoardMenu.of(winter, Difficulty.EASY, true, config, List.of());

		assertEquals(Optional.of(Difficulty.EASY), menu.difficultyAt(11));
		assertEquals(Optional.of(Difficulty.NORMAL), menu.difficultyAt(13));
		assertEquals(Optional.of(Difficulty.HARD), menu.difficultyAt(15));
		assertEquals(Optional.empty(), menu.difficultyAt(12));
		assertEquals(Optional.empty(), menu.difficultyAt(BoardMenu.INFO_SLOT));
		assertEquals(26, BoardMenu.INFO_SLOT);
	}

	@Test
	void eachOptionShowsItsMultipliersAgainstNormalsAndThisDungeonsTimeLimit() {
		BoardMenu menu = BoardMenu.of(winter, Difficulty.EASY, true, config, List.of());

		BoardMenu.Option normal = menu.options().get(0);
		BoardMenu.Option medium = menu.options().get(1);
		BoardMenu.Option hard = menu.options().get(2);
		assertEquals(new BoardMenu.Option(11, Difficulty.EASY, "×0.67", "×0.8", "×0.67", "60:00", true), normal);
		assertEquals(new BoardMenu.Option(13, Difficulty.NORMAL, "×1", "×1", "×1", "60:00", false), medium);
		assertEquals(new BoardMenu.Option(15, Difficulty.HARD, "×1.33", "×1.2", "×1.33", "60:00", false), hard);
		assertEquals("+50% per extra player", menu.extraPlayerNote());
	}

	@Test
	void timeLimitFollowsTheDungeonsBaseTime() throws DungeonException {
		winter.setBaseTimeMinutes(20);

		BoardMenu menu = BoardMenu.of(winter, Difficulty.HARD, true, config, List.of());

		assertEquals("20:00", menu.options().get(2).timeLimit());
		assertTrue(menu.options().get(2).selected());
		assertFalse(menu.options().get(0).selected());
	}

	@Test
	void infoShowsTheDifficultyAndWhoIsInTheZone() throws DungeonException {
		winter.setMaxPlayers(OptionalInt.of(6));

		BoardMenu.Info info = BoardMenu.of(winter, Difficulty.NORMAL, true, config, List.of("Alex", "Sam")).info();

		assertEquals(new BoardMenu.Info("Winter", Difficulty.NORMAL, List.of("Alex", "Sam"), OptionalInt.of(6)), info);
	}
}
