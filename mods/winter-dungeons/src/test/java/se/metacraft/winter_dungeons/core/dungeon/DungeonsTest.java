package se.metacraft.winter_dungeons.core.dungeon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.run.Runs;

import static org.junit.jupiter.api.Assertions.*;

class DungeonsTest {
	private final Dungeons dungeons = new Dungeons();
	private final Runs noRuns = new Runs(java.util.UUID::randomUUID);

	@Test
	void newDungeonStartsClosed() throws DungeonException {
		Dungeon winter = dungeons.create("Winter");

		assertEquals("Winter", winter.name());
		assertFalse(winter.isOpen());
		assertSame(winter, dungeons.get("Winter").orElseThrow());
	}

	@ParameterizedTest
	@ValueSource(strings = {"create", "delete", "list", "reload", "Reload"})
	void reservedNamesAreRefused(String name) {
		DungeonException e = assertThrows(DungeonException.class, () -> dungeons.create(name));

		assertEquals("'" + name + "' is a reserved name", e.getMessage());
		assertTrue(dungeons.get(name).isEmpty());
	}

	@Test
	void namesAreUniqueIgnoringCase() throws DungeonException {
		dungeons.create("Winter");

		DungeonException e = assertThrows(DungeonException.class, () -> dungeons.create("winter"));

		assertEquals("Winter already exists", e.getMessage());
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "two words", "../evil", "a.b", "abcdefghijklmnopqrstuvwxyz0123456"})
	void namesMustBeFileSafeWords(String name) {
		DungeonException e = assertThrows(DungeonException.class, () -> dungeons.create(name));

		assertEquals("Dungeon names may only use letters, digits, _ and - (max 32)", e.getMessage());
	}

	@Test
	void lookupIgnoresCase() throws DungeonException {
		Dungeon winter = dungeons.create("Winter");

		assertSame(winter, dungeons.get("WINTER").orElseThrow());
	}

	@Test
	void deleteRemovesTheDungeon() throws DungeonException {
		dungeons.create("Winter");

		Dungeon removed = dungeons.delete("winter", noRuns);

		assertEquals("Winter", removed.name());
		assertTrue(dungeons.get("Winter").isEmpty());
	}

	@Test
	void deleteIsRefusedWhileARunIsActive() throws DungeonException {
		Dungeon winter = dungeons.create("Winter");
		winter.setQueuePos1(new BlockLocation("minecraft:overworld", 0, 64, 0));
		winter.setQueuePos2(new BlockLocation("minecraft:overworld", 4, 66, 4));
		winter.setStart(new Point("minecraft:overworld", 100, 64, 100, 0f, 0f));
		winter.setExit(new Point("minecraft:overworld", -10, 64, -10, 0f, 0f));
		Runs runs = new Runs(java.util.UUID::randomUUID);
		runs.start(winter, Difficulty.EASY, java.util.List.of(java.util.UUID.randomUUID()), DungeonsConfig.defaults(), 0, 0);

		DungeonException e = assertThrows(DungeonException.class, () -> dungeons.delete("winter", runs));

		assertEquals("Winter has an active Run - wait for it to end", e.getMessage());
		assertTrue(dungeons.get("Winter").isPresent());
	}

	@Test
	void deletingAnUnknownDungeonIsRefused() {
		DungeonException e = assertThrows(DungeonException.class, () -> dungeons.delete("Nope", noRuns));

		assertEquals("No Dungeon named Nope", e.getMessage());
	}

	@Test
	void listIsSortedByName() throws DungeonException {
		dungeons.create("Winter");
		dungeons.create("autumn");
		dungeons.create("Spring");

		assertEquals(java.util.List.of("autumn", "Spring", "Winter"),
				dungeons.all().stream().map(Dungeon::name).toList());
	}

	@Test
	void loadedDungeonsAreAddedWithTheSameNameRules() throws DungeonException {
		Dungeon loaded = new Dungeon("Winter");
		dungeons.add(loaded);

		assertSame(loaded, dungeons.get("Winter").orElseThrow());
		assertThrows(DungeonException.class, () -> dungeons.add(new Dungeon("WINTER")));
		assertThrows(DungeonException.class, () -> dungeons.add(new Dungeon("list")));
	}
}
