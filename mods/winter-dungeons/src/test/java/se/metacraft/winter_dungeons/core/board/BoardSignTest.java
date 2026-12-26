package se.metacraft.winter_dungeons.core.board;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.Dungeons;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BoardSignTest {
	private static final String OVERWORLD = "minecraft:overworld";

	private final Dungeons dungeons = new Dungeons();
	private final Dungeon winter = dungeons.create("Winter");

	/** The fields above may throw. */
	BoardSignTest() throws DungeonException {
	}

	@Test
	void showsTheDungeonNameThenWhatToDo() throws DungeonException {
		dungeons.placeBoard(winter, new BlockLocation(OVERWORLD, -41, 64, 14));

		BoardSign sign = BoardSign.of(winter).orElseThrow();

		assertEquals(List.of(
				List.of(new BoardSign.Part(BoardSign.Role.NAME, "Winter")),
				List.of(new BoardSign.Part(BoardSign.Role.LABEL, "Choose Difficulty · "),
						new BoardSign.Part(BoardSign.Role.VALUE, "Right-click"))),
				sign.lines());
	}

	@Test
	void floatsCentredAboveTheLectern() throws DungeonException {
		dungeons.placeBoard(winter, new BlockLocation(OVERWORLD, -41, 64, 14));

		BoardSign sign = BoardSign.of(winter).orElseThrow();

		assertEquals(OVERWORLD, sign.dimension());
		assertEquals(-40.5, sign.x());
		assertEquals(65.2, sign.y(), 1e-9);
		assertEquals(14.5, sign.z());
	}

	@Test
	void noBoardMeansNoSign() {
		assertEquals(Optional.empty(), BoardSign.of(winter));
	}

	@Test
	void signsAreTaggedWithTheirDungeonIgnoringCase() {
		Set<String> tags = BoardSign.tags("Winter");

		assertTrue(tags.contains(BoardSign.MARK));
		assertEquals(Optional.of("winter"), BoardSign.dungeonOf(tags));
		assertEquals(Optional.empty(), BoardSign.dungeonOf(Set.of("something_else")));
	}

	@Test
	void aSignIsInPlaceOnlyAtItsBoardsCurrentPosition() throws DungeonException {
		dungeons.placeBoard(winter, new BlockLocation(OVERWORLD, -41, 64, 14));
		BoardSign sign = BoardSign.of(winter).orElseThrow();

		assertTrue(sign.isAt(OVERWORLD, -40.5, 65.2, 14.5));
		assertFalse(sign.isAt(OVERWORLD, 10.5, 65.2, 14.5));
		assertFalse(sign.isAt("minecraft:the_nether", -40.5, 65.2, 14.5));
	}

	@Test
	void theLecternBookIsTitledAfterTheDungeon() {
		assertEquals("Winter", BoardSign.bookTitle(winter));
	}
}
