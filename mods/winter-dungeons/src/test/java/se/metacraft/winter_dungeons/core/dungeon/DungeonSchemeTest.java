package se.metacraft.winter_dungeons.core.dungeon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.InfoLine;
import se.metacraft.winter_dungeons.core.util.ColourScheme;
import se.metacraft.winter_dungeons.core.util.ColourSchemes;
import se.metacraft.winter_dungeons.mc.dungeon.DungeonStore;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class DungeonSchemeTest {
	@TempDir
	Path worldDungeonsDir;

	@Test
	void newDungeonUsesTheDefaultScheme() {
		assertEquals("default", new Dungeon("Winter").scheme());
	}

	@Test
	void schemeCanBeSetToAKnownScheme() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");

		winter.setScheme("Winter", ColourSchemes.shipped());

		assertEquals("winter", winter.scheme());
	}

	@Test
	void unknownSchemeIsRefused() {
		Dungeon winter = new Dungeon("Winter");

		DungeonException e = assertThrows(DungeonException.class,
				() -> winter.setScheme("lava", ColourSchemes.shipped()));

		assertEquals("Unknown colour scheme lava (schemes: default, winter, christmas)", e.getMessage());
		assertEquals("default", winter.scheme());
	}

	@Test
	void schemeIsSavedAndLoadedBack() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setScheme("winter", ColourSchemes.shipped());

		new DungeonStore(worldDungeonsDir).save(winter);

		assertEquals("winter", new DungeonStore(worldDungeonsDir).loadAll().dungeons().getFirst().scheme());
	}

	@Test
	void fileWithoutASchemeLoadsWithTheDefault() throws Exception {
		Files.createDirectories(worldDungeonsDir);
		Files.writeString(worldDungeonsDir.resolve("Winter.json"), "{\"formatVersion\": 1, \"name\": \"Winter\"}");

		assertEquals("default", new DungeonStore(worldDungeonsDir).loadAll().dungeons().getFirst().scheme());
	}

	@Test
	void schemeRemovedFromTheConfigFallsBackToTheDefaultColours() throws Exception {
		Files.createDirectories(worldDungeonsDir);
		Files.writeString(worldDungeonsDir.resolve("Winter.json"),
				"{\"formatVersion\": 1, \"name\": \"Winter\", \"scheme\": \"lava\"}");
		Dungeon loaded = new DungeonStore(worldDungeonsDir).loadAll().dungeons().getFirst();

		assertEquals("lava", loaded.scheme());
		assertEquals(new ColourScheme("gold", "gray", "white"), ColourSchemes.shipped().of(loaded.scheme()));
	}

	@Test
	void infoShowsTheScheme() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setScheme("winter", ColourSchemes.shipped());

		assertTrue(DungeonInfo.describe(winter).contains(new InfoLine("Colour scheme", "winter")));
	}
}
