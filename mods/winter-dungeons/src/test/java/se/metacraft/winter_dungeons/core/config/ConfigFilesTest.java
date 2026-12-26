package se.metacraft.winter_dungeons.core.config;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawDistances;
import se.metacraft.winter_dungeons.core.maze.MazeDifficulty;
import se.metacraft.winter_dungeons.core.util.ColourScheme;
import se.metacraft.winter_dungeons.mc.config.ConfigFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Config files on servers must keep loading, and are never overwritten. */
class ConfigFilesTest {
	private static final Path FILES = Path.of("src/test/resources/config-files");

	@TempDir
	Path dir;

	private DungeonsConfig load(String file) throws Exception {
		Path path = dir.resolve("dungeons.json");
		Files.copy(FILES.resolve(file), path);
		DungeonsConfig loaded = new ConfigFile(path, sound -> true).load();
		assertEquals(Files.readString(FILES.resolve(file)), Files.readString(path));
		return loaded;
	}

	/** defaults.json was written before the file was read and written with codecs. */
	@Test
	void aFileFromBeforeTheCodecsLoads() throws Exception {
		assertEquals(DungeonsConfig.defaults(), load("defaults.json"));
	}

	/** Normal, Medium and Hard became Easy, Normal and Hard; what a row leaves out is its new Difficulty's default. */
	@Test
	void aFileWithTheOldDifficultiesLoads() throws Exception {
		DungeonsConfig config = load("old-names.json");

		assertEquals(Map.of(Difficulty.EASY, new DifficultySettings(1.1, 1.0, 1.0, 1.0),
				Difficulty.NORMAL, new DifficultySettings(1.6, 1.25, 1.5, 1.0),
				Difficulty.HARD, new DifficultySettings(2.1, 1.5, 2.0, 1.0)), config.difficulties());
		assertEquals(Map.of(Difficulty.EASY, new JigsawDistances(11, 20), Difficulty.NORMAL, new JigsawDistances(16, 25),
				Difficulty.HARD, new JigsawDistances(20, 32)), config.rooms().jigsaws());
		assertEquals(Map.of(Difficulty.EASY, 1.5, Difficulty.NORMAL, 1.4, Difficulty.HARD, 1.3),
				config.rooms().rails().fuel());
		assertEquals(Map.of(Difficulty.EASY, new MazeDifficulty(0.07, 0.75, 0), Difficulty.NORMAL,
				new MazeDifficulty(0.04, 0.9, 4), Difficulty.HARD, new MazeDifficulty(0, 1, 2)),
				config.rooms().maze().difficulties());
		assertEquals(new ColourScheme("red", "gold", "white"), config.schemes().of("medium"));
	}

	@Test
	void aBrokenFileIsRefusedAndLeftAlone() throws Exception {
		Path path = dir.resolve("dungeons.json");
		for (String broken : List.of("", "{ \"countdownSeconds\": ", "[]", "{ \"countdownSeconds\": 0 }",
				"{ \"countdownSeconds\": \"soon\" }", "{ \"rooms\": 3 }", "{ \"boss\": { \"players\": [ 1 ] } }")) {
			Files.writeString(path, broken);
			DungeonException e = assertThrows(DungeonException.class, () -> new ConfigFile(path, sound -> true).load(), broken);
			assertTrue(e.getMessage().startsWith("dungeons.json is invalid: "), e.getMessage());
			assertEquals(broken, Files.readString(path));
		}
		try (var files = Files.list(dir)) {
			assertEquals(1, files.count());
		}
	}

	@Test
	void theWrittenDefaultsAreTheSameAsBeforeTheCodecs() throws Exception {
		Path path = dir.resolve("dungeons.json");
		new ConfigFile(path, sound -> true).load();

		assertEquals(JsonParser.parseString(Files.readString(FILES.resolve("defaults.json"))),
				JsonParser.parseString(Files.readString(path)));
	}

	/** The check is in the codec, so the config screen can't save such a sound either. */
	@Test
	void anUnknownSoundIsRefusedAndTheSettingsStay() throws Exception {
		Path path = dir.resolve("dungeons.json");
		ConfigFile file = new ConfigFile(path, sound -> !sound.equals("minecraft:gone"));
		Files.writeString(path, "{ \"countdownSeconds\": 10 }");
		file.load();
		Files.writeString(path, "{ \"countdownSeconds\": 12, \"sounds\": { \"victory\": { \"sound\": \"gone\" } } }");

		DungeonException e = assertThrows(DungeonException.class, file::load);

		assertEquals("dungeons.json is invalid: sounds.victory: minecraft:gone is not a Minecraft sound", e.getMessage());
		assertEquals(10, file.get().countdownSeconds());
	}

	@Test
	void withoutSettingsABrokenFileLeavesTheDefaults() throws Exception {
		Path path = dir.resolve("dungeons.json");
		Files.writeString(path, "{ oops");
		ConfigFile file = new ConfigFile(path, sound -> true);

		assertThrows(DungeonException.class, file::load);

		assertEquals(DungeonsConfig.defaults(), file.get());
		assertEquals("{ oops", Files.readString(path));
	}

	@Test
	void aFileCanBeFixedAfterASyntaxError() throws Exception {
		Path path = dir.resolve("dungeons.json");
		ConfigFile file = new ConfigFile(path, sound -> true);
		Files.writeString(path, "{ \"countdownSeconds\": ");
		assertThrows(DungeonException.class, file::load);

		Files.writeString(path, "{ \"countdownSeconds\": 10, \"rooms\": { \"checkpointDamage\": 2 } }");

		assertEquals(10, file.load().countdownSeconds());
	}

	/** Each of these used to load and then stall or crash the server later. */
	@Test
	void valuesThatWouldHurtTheServerAreRefused() throws Exception {
		Path path = dir.resolve("dungeons.json");
		for (String broken : List.of("\"difficulties\": { \"hard\": { \"mobHealth\": 1e999 } }",
				"\"difficulties\": { \"hard\": { \"mobCount\": 150 } }", "\"difficulties\": { \"hard\": { \"timeLimit\": 0 } }",
				"\"extraPlayerBonus\": 1e999", "\"extraPlayerBonus\": 50", "\"countdownSeconds\": 2000000000",
				"\"boss\": { \"healthMultiplier\": 0 }",
				"\"boss\": { \"players\": [ { \"health\": 1, \"minions\": 100000, \"damage\": 1 } ] }",
				"\"rooms\": { \"bridge\": { \"health\": 1e999 } }", "\"rooms\": { \"players\": [ { \"chests\": 100000,"
						+ " \"snowmanHealth\": 1, \"ornaments\": 2, \"farthestOrnament\": 1, \"presents\": 1 } ] }")) {
			Files.writeString(path, "{ " + broken + " }");
			assertThrows(DungeonException.class, () -> new ConfigFile(path, sound -> true).load(), broken);
		}
	}

	@Test
	void whenTheFileCantBeWrittenTheDefaultsAreUsed() throws Exception {
		Files.writeString(dir.resolve("config"), "a file where the folder should be");
		ConfigFile file = new ConfigFile(dir.resolve("config").resolve("dungeons.json"), sound -> true);

		DungeonException e = assertThrows(DungeonException.class, file::load);

		assertTrue(e.getMessage().startsWith("dungeons.json can't be written: "), e.getMessage());
		assertEquals(DungeonsConfig.defaults(), file.get());
	}
}
