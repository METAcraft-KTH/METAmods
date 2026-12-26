package se.metacraft.winter_dungeons.core.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.sound.Sound;
import se.metacraft.winter_dungeons.core.sound.SoundCue;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.core.sound.SoundSettings;
import se.metacraft.winter_dungeons.mc.config.ConfigFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SoundConfigTest {
	@TempDir
	Path configDir;

	private DungeonsConfig load(String json) throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, json);
		return new ConfigFile(path, sound -> true).load();
	}

	@Test
	void createdFileListsEveryMomentWithItsDefault() throws Exception {
		Path path = configDir.resolve("dungeons.json");
		new ConfigFile(path, sound -> true).load();

		JsonObject sounds = JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonObject("sounds");
		assertEquals(SoundMoment.values().length, sounds.size());
		JsonObject page = sounds.getAsJsonObject("boardOpen");
		assertEquals("minecraft:item.book.page_turn", page.get("sound").getAsString());
		assertEquals(1.0, page.get("volume").getAsDouble());
		assertEquals(1.0, page.get("pitch").getAsDouble());
		assertTrue(page.get("enabled").getAsBoolean());
	}

	@Test
	void missingSoundsSectionFallsBackToTheDefaults() throws Exception {
		DungeonsConfig config = load("{}");

		assertEquals(SoundSettings.defaults(), config.sounds());
		assertEquals(Optional.of(new Sound("minecraft:ui.toast.challenge_complete", 1.0, 1.0)),
				config.sounds().play(SoundCue.of(SoundMoment.VICTORY)));
	}

	@Test
	void missingEntriesAndKeysFallBackToTheDefaults() throws Exception {
		DungeonsConfig config = load("{ \"sounds\": { \"victory\": { \"volume\": 0.3 } } }");

		assertEquals(Optional.of(new Sound("minecraft:ui.toast.challenge_complete", 0.3, 1.0)),
				config.sounds().play(SoundCue.of(SoundMoment.VICTORY)));
		assertEquals(SoundSettings.defaults().play(SoundCue.of(SoundMoment.BOARD_OPEN)),
				config.sounds().play(SoundCue.of(SoundMoment.BOARD_OPEN)));
	}

	@Test
	void aSoundCanBeReplacedAndTheNamespaceIsOptional() throws Exception {
		DungeonsConfig config = load("{ \"sounds\": { \"bossSpawn\": { \"sound\": \"entity.ender_dragon.growl\", "
				+ "\"pitch\": 0.8 } } }");

		Sound boss = config.sounds().play(SoundCue.of(SoundMoment.BOSS_SPAWN)).orElseThrow();
		assertEquals("minecraft:entity.ender_dragon.growl", boss.id());
		assertEquals(0.8, boss.pitch());
	}

	@Test
	void aSoundCanBeDisabled() throws Exception {
		DungeonsConfig config = load("{ \"sounds\": { \"lastTenSeconds\": { \"enabled\": false } } }");

		assertEquals(Optional.empty(), config.sounds().play(SoundCue.of(SoundMoment.LAST_TEN_SECONDS)));
	}

	@Test
	void thePitchFactorScalesTheConfiguredPitch() throws Exception {
		DungeonsConfig config = load("{ \"sounds\": { \"difficultyChime\": { \"pitch\": 0.8 } } }");

		Sound hard = config.sounds().play(SoundCue.difficulty(SoundMoment.DIFFICULTY_CHIME, Difficulty.HARD)).orElseThrow();
		assertEquals(0.8 * Math.pow(2, 7 / 12.0), hard.pitch(), 1e-9);
	}

	@Test
	void malformedSoundIdIsRefusedWithTheReason() throws Exception {
		DungeonException e = assertThrows(DungeonException.class,
				() -> load("{ \"sounds\": { \"victory\": { \"sound\": \"Big Fanfare!\" } } }"));

		assertEquals("dungeons.json is invalid: sounds.victory: \"Big Fanfare!\" is not a sound id", e.getMessage());
	}

	@Test
	void unknownMomentIsRefused() throws Exception {
		DungeonException e = assertThrows(DungeonException.class,
				() -> load("{ \"sounds\": { \"victroy\": { \"volume\": 1 } } }"));

		assertTrue(e.getMessage().contains("sounds.victroy is not a sound moment"), e.getMessage());
	}

	@Test
	void volumeAndPitchMustBePositive() throws Exception {
		assertThrows(DungeonException.class, () -> load("{ \"sounds\": { \"victory\": { \"volume\": -1 } } }"));
		assertThrows(DungeonException.class, () -> load("{ \"sounds\": { \"victory\": { \"pitch\": 0 } } }"));
	}

	@Test
	void unknownSoundIdsAreReportedAgainstTheRegistry() throws Exception {
		DungeonsConfig config = load("{ \"sounds\": { \"victory\": { \"sound\": \"minecraft:no.such.sound\" } } }");

		DungeonException e = assertThrows(DungeonException.class,
				() -> config.sounds().checkKnown(id -> !id.equals("minecraft:no.such.sound")));

		assertEquals("sounds.victory: minecraft:no.such.sound is not a Minecraft sound", e.getMessage());
	}

	@Test
	void louderSoundsAreHeardFartherAway() {
		assertEquals(16, new Sound("minecraft:a", 0.5, 1).range());
		assertEquals(64, SoundMoment.RAILS_GATE.defaultSound().range());
	}

	@Test
	void aConfigFromBeforeTheRoomsHasTheirSounds() throws Exception {
		DungeonsConfig config = load("{ \"sounds\": { \"victory\": { \"volume\": 0.5 } } }");

		assertEquals(new Sound("minecraft:block.beacon.activate", 1.5, 1.2),
				config.sounds().play(SoundCue.of(SoundMoment.JIGSAW_UNLOCKED)).orElseThrow());
	}

	@Test
	void disabledSoundsAreNotCheckedAgainstTheRegistry() throws Exception {
		DungeonsConfig config = load("{ \"sounds\": { \"victory\": { \"sound\": \"x:gone\", \"enabled\": false } } }");

		assertDoesNotThrow(() -> config.sounds().checkKnown(id -> !id.equals("x:gone")));
	}

	@Test
	void allDefaultIdsAreListedForTheBootCheck() {
		Set<String> ids = SoundSettings.defaults().enabledIds();

		assertTrue(ids.contains("minecraft:item.book.page_turn"));
		assertTrue(ids.contains("minecraft:entity.wither.spawn"));
	}
}
