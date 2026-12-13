package se.metacraft.winter_dungeons.core.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.metacraft.winter_dungeons.core.boss.BossParty;
import se.metacraft.winter_dungeons.core.boss.BossSettings;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.run.SpectatorMode;
import se.metacraft.winter_dungeons.core.util.ColourScheme;
import se.metacraft.winter_dungeons.core.util.ColourSchemes;
import se.metacraft.winter_dungeons.mc.config.ConfigFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ConfigFileTest {
	@TempDir
	Path configDir;

	@Test
	void missingFileIsCreatedWithTheSpecDefaults() throws DungeonException {
		ConfigFile file = new ConfigFile(configDir.resolve("dungeons.json"), sound -> true);

		DungeonsConfig config = file.load();

		assertTrue(Files.isRegularFile(configDir.resolve("dungeons.json")));
		assertEquals(30, config.countdownSeconds());
		assertEquals(new DifficultySettings(1.0, 1.0, 1.0, 1.0), config.difficulty(Difficulty.EASY));
		assertEquals(new DifficultySettings(1.5, 1.25, 1.5, 1.0), config.difficulty(Difficulty.NORMAL));
		assertEquals(new DifficultySettings(2.0, 1.5, 2.0, 1.0), config.difficulty(Difficulty.HARD));
		assertEquals(0.5, config.extraPlayerBonus());
		assertEquals(new BossSettings(5.0, 1.5), config.boss());
	}

	@Test
	void createdFileReadsBackAsTheDefaults() throws DungeonException {
		ConfigFile file = new ConfigFile(configDir.resolve("dungeons.json"), sound -> true);
		file.load();

		assertEquals(DungeonsConfig.defaults(), file.load());
	}

	@Test
	void reloadPicksUpHandEdits() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		ConfigFile file = new ConfigFile(path, sound -> true);
		file.load();
		Files.writeString(path, Files.readString(path).replace("\"countdownSeconds\": 30", "\"countdownSeconds\": 10"));

		DungeonsConfig config = file.load();

		assertEquals(10, config.countdownSeconds());
		assertEquals(new DifficultySettings(2.0, 1.5, 2.0, 1.0), config.difficulty(Difficulty.HARD));
	}

	@Test
	void missingKeysFallBackToDefaults() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, "{ \"difficulties\": { \"hard\": { \"mobHealth\": 3.0 } } }");

		DungeonsConfig config = new ConfigFile(path, sound -> true).load();

		assertEquals(30, config.countdownSeconds());
		assertEquals(new DifficultySettings(3.0, 1.5, 2.0, 1.0), config.difficulty(Difficulty.HARD));
		assertEquals(new DifficultySettings(1.5, 1.25, 1.5, 1.0), config.difficulty(Difficulty.NORMAL));
	}

	@Test
	void theBossTableByPartySizeCanBeEdited() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, "{ \"boss\": { \"players\": [ { \"health\": 2, \"minions\": 4, \"damage\": 0.9 } ] } }");

		BossSettings boss = new ConfigFile(path, sound -> true).load().boss();

		assertEquals(java.util.List.of(new BossParty(2, 4, 0.9)), boss.players());
		assertEquals(5.0, boss.healthMultiplier());
	}

	@Test
	void aBrokenBossTableIsRefused() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		for (String rows : java.util.List.of("[]", "[ { \"health\": 2 } ]",
				"[ { \"health\": 0, \"minions\": 3, \"damage\": 1 } ]")) {
			Files.writeString(path, "{ \"boss\": { \"players\": " + rows + " } }");
			assertThrows(DungeonException.class, () -> new ConfigFile(path, sound -> true).load(), rows);
		}
	}

	@Test
	void brokenFileIsRefusedWithAReason() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, "{ \"countdownSeconds\": ");

		DungeonException e = assertThrows(DungeonException.class, () -> new ConfigFile(path, sound -> true).load());

		assertTrue(e.getMessage().startsWith("dungeons.json is invalid: "), e.getMessage());
	}

	@Test
	void countdownMustBePositive() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, "{ \"countdownSeconds\": 0 }");

		DungeonException e = assertThrows(DungeonException.class, () -> new ConfigFile(path, sound -> true).load());

		assertEquals("dungeons.json is invalid: countdownSeconds must be at least 1", e.getMessage());
	}
	@Test
	void spectatorModeDefaultsToTheLock() throws DungeonException {
		DungeonsConfig config = new ConfigFile(configDir.resolve("dungeons.json"), sound -> true).load();

		assertEquals(SpectatorMode.LOCK, config.spectatorMode());
	}

	@Test
	void spectatorModeCanBeSwitchedToTheFallback() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		ConfigFile file = new ConfigFile(path, sound -> true);
		file.load();
		Files.writeString(path, Files.readString(path).replace("\"spectatorMode\": \"lock\"", "\"spectatorMode\": \"fallback\""));

		assertEquals(SpectatorMode.FALLBACK, file.load().spectatorMode());
	}

	@Test
	void unknownSpectatorModeIsRefused() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, "{ \"spectatorMode\": \"orbit\" }");

		DungeonException e = assertThrows(DungeonException.class, () -> new ConfigFile(path, sound -> true).load());

		assertEquals("dungeons.json is invalid: spectatorMode must be \"lock\" or \"fallback\"", e.getMessage());
	}

	@Test
	void createdFileListsTheShippedSchemes() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		DungeonsConfig config = new ConfigFile(path, sound -> true).load();

		assertEquals(ColourSchemes.shipped(), config.schemes());
		assertTrue(Files.readString(path).contains("\"winter\""));
	}

	@Test
	void missingSchemesSectionFallsBackToTheShippedSchemes() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, "{ \"countdownSeconds\": 20 }");

		assertEquals(ColourSchemes.shipped(), new ConfigFile(path, sound -> true).load().schemes());
	}

	@Test
	void schemesCanBeAddedInTheConfig() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, "{ \"schemes\": { \"Lava\": { \"name\": \"red\", \"label\": \"gold\", \"value\": \"#FFEEDD\" } } }");

		ColourSchemes schemes = new ConfigFile(path, sound -> true).load().schemes();

		assertEquals(new ColourScheme("red", "gold", "#FFEEDD"), schemes.of("lava"));
		assertEquals(new ColourScheme("gold", "gray", "white"), schemes.of("default"));
		assertEquals(java.util.List.of("default", "lava"), schemes.names());
	}

	@Test
	void invalidSchemeColourIsRefusedWithTheReason() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, "{ \"schemes\": { \"lava\": { \"name\": \"orange\", \"label\": \"gold\", \"value\": \"white\" } } }");

		DungeonException e = assertThrows(DungeonException.class, () -> new ConfigFile(path, sound -> true).load());

		assertEquals("dungeons.json is invalid: scheme lava: name colour \"orange\" is not a Minecraft colour name or #RRGGBB",
				e.getMessage());
	}

	@Test
	void schemeMissingAColourIsRefused() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, "{ \"schemes\": { \"lava\": { \"name\": \"red\", \"label\": \"gold\" } } }");

		DungeonException e = assertThrows(DungeonException.class, () -> new ConfigFile(path, sound -> true).load());

		assertEquals("dungeons.json is invalid: scheme lava: value colour is missing", e.getMessage());
	}

	@Test
	void schemeNameMustBeUsableInACommand() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, "{ \"schemes\": { \"deep sea\": { \"name\": \"blue\", \"label\": \"gray\", \"value\": \"white\" } } }");

		DungeonException e = assertThrows(DungeonException.class, () -> new ConfigFile(path, sound -> true).load());

		assertEquals("dungeons.json is invalid: scheme name \"deep sea\" may only use letters, digits, _ and -",
				e.getMessage());
	}

	@Test
	void resourcePackSettingsDefaultForOlderFiles() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, "{ \"countdownSeconds\": 20 }");

		ResourcePackSettings pack = new ConfigFile(path, sound -> true).load().resourcePack();

		assertEquals(ResourcePackSettings.DEFAULT, pack);
		assertFalse(pack.enabled());
		assertFalse(pack.selfHosted());
		assertTrue(pack.localOnly());
		assertEquals("http://localhost:25580/abc.zip", pack.downloadUrl("abc"));
	}

	@Test
	void resourcePackSettingsAreRead() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, "{ \"resourcePack\": { \"enabled\": true, \"address\": \"play.example.org\", \"port\": 8080, \"required\": true } }");

		ResourcePackSettings pack = new ConfigFile(path, sound -> true).load().resourcePack();

		assertTrue(pack.selfHosted());
		assertTrue(pack.required());
		assertFalse(pack.localOnly());
		assertEquals("http://play.example.org:8080/abc.zip", pack.downloadUrl("abc"));

		Files.writeString(path, "{ \"resourcePack\": { \"enabled\": true, \"url\": \"https://example.org/pack.zip\" } }");
		ResourcePackSettings hosted = new ConfigFile(path, sound -> true).load().resourcePack();
		assertFalse(hosted.selfHosted());
		assertEquals("https://example.org/pack.zip", hosted.downloadUrl("abc"));
	}

	@Test
	void resourcePackPortMustBeAPort() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, "{ \"resourcePack\": { \"port\": 70000 } }");

		DungeonException e = assertThrows(DungeonException.class, () -> new ConfigFile(path, sound -> true).load());

		assertEquals("dungeons.json is invalid: resourcePack.port must be 1 to 65535", e.getMessage());
	}
}
