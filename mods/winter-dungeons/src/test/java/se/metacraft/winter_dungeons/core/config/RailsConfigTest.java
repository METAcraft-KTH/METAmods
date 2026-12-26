package se.metacraft.winter_dungeons.core.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.rails.RailsConfig;
import se.metacraft.winter_dungeons.mc.config.ConfigFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RailsConfigTest {
	@TempDir
	Path configDir;

	private RailsConfig load(String rails) throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, "{ \"rooms\": { \"rails\": { " + rails + " } } }");
		return new ConfigFile(path, sound -> true).load().rooms().rails();
	}

	@Test
	void theDefaultsAreTheSpecs() {
		assertEquals(new RailsConfig(Map.of(Difficulty.EASY, 1.08, Difficulty.NORMAL, 1.04, Difficulty.HARD, 1.0), 1.3, 3,
				5, 8), DungeonsConfig.defaults().rooms().rails());
	}

	@Test
	void theConfigFileHoldsThem() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		DungeonsConfig written = new ConfigFile(path, sound -> true).load();
		assertTrue(Files.readString(path).contains("\"chestSpacing\": 8.0"));
		assertEquals(written.rooms(), new ConfigFile(path, sound -> true).load().rooms());
	}

	@Test
	void theyCanBeEdited() throws Exception {
		assertEquals(new RailsConfig(Map.of(Difficulty.EASY, 1.08, Difficulty.NORMAL, 1.04, Difficulty.HARD, 1.05), 2, 4.5,
				3, 4), load("\"fuel\": { \"hard\": 1.05 }, \"rails\": 2, \"cartSpeed\": 4.5, \"returnSeconds\": 3,"
				+ " \"chestSpacing\": 4"));
	}

	@Test
	void valuesThatCouldMakeARunImpossibleAreRefused() {
		for (String broken : List.of("\"fuel\": { \"hard\": 0.9 }", "\"rails\": 0.99", "\"cartSpeed\": 0",
				"\"cartSpeed\": 21", "\"returnSeconds\": -1", "\"chestSpacing\": 1")) {
			DungeonException e = assertThrows(DungeonException.class, () -> load(broken), broken);
			assertTrue(e.getMessage().startsWith("dungeons.json is invalid: rooms.rails."), e.getMessage());
		}
	}
}
