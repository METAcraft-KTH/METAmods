package se.metacraft.winter_dungeons.core.board;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.Dungeons;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class BoardPlacementTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private static final BlockLocation HERE = new BlockLocation(OVERWORLD, 2, 64, -2);
	private static final BlockLocation THERE = new BlockLocation(OVERWORLD, 9, 64, 3);

	private final Dungeons dungeons = new Dungeons();
	private final Dungeon winter = dungeons.create("Winter");

	/** The fields above may throw. */
	BoardPlacementTest() throws DungeonException {
	}

	@Test
	void placingTheBoardSetsItAndThereWasNoOldOne() throws DungeonException {
		Optional<BlockLocation> old = dungeons.placeBoard(winter, HERE);

		assertEquals(Optional.empty(), old);
		assertEquals(HERE, winter.board());
	}

	@Test
	void placingItAgainMovesItAndReportsTheOldBlockToRemove() throws DungeonException {
		dungeons.placeBoard(winter, HERE);

		Optional<BlockLocation> old = dungeons.placeBoard(winter, THERE);

		assertEquals(Optional.of(HERE), old);
		assertEquals(THERE, winter.board());
		assertEquals(Optional.empty(), dungeons.boardAt(HERE));
	}

	@Test
	void placingItOnTheSameBlockAgainHasNothingToRemove() throws DungeonException {
		dungeons.placeBoard(winter, HERE);

		assertEquals(Optional.empty(), dungeons.placeBoard(winter, HERE));
	}

	@Test
	void theLecternBlockFindsItsDungeon() throws DungeonException {
		dungeons.placeBoard(winter, HERE);

		assertEquals(Optional.of(winter), dungeons.boardAt(HERE));
		assertEquals(Optional.empty(), dungeons.boardAt(new BlockLocation("minecraft:the_nether", 2, 64, -2)));
	}

	@Test
	void twoDungeonsCantShareABoard() throws DungeonException {
		Dungeon desert = dungeons.create("Desert");
		dungeons.placeBoard(winter, HERE);

		DungeonException e = assertThrows(DungeonException.class, () -> dungeons.placeBoard(desert, HERE));

		assertEquals("That block is already Winter's Difficulty Board", e.getMessage());
		assertNull(desert.board());
	}
}
