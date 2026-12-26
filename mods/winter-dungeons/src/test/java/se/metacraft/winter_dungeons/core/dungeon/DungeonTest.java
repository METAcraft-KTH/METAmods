package se.metacraft.winter_dungeons.core.dungeon;

import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.*;

class DungeonTest {
	private final Dungeon winter = new Dungeon("Winter");

	@Test
	void baseTimeMustBeAtLeastOneMinute() {
		DungeonException e = assertThrows(DungeonException.class, () -> winter.setBaseTimeMinutes(0));

		assertEquals("Time limit must be at least 1 minute", e.getMessage());
		assertEquals(60, winter.baseTimeMinutes());
	}

	@Test
	void maxPlayersMustBeAtLeastOne() {
		DungeonException e = assertThrows(DungeonException.class, () -> winter.setMaxPlayers(OptionalInt.of(0)));

		assertEquals("Max players must be at least 1", e.getMessage());
		assertTrue(winter.maxPlayers().isEmpty());
	}

	@Test
	void maxPlayersCanBeCleared() throws DungeonException {
		winter.setMaxPlayers(OptionalInt.of(4));

		winter.setMaxPlayers(OptionalInt.empty());

		assertTrue(winter.maxPlayers().isEmpty());
	}
}
