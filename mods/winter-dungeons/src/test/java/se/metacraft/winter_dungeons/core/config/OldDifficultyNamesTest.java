package se.metacraft.winter_dungeons.core.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;

import static org.junit.jupiter.api.Assertions.*;

class OldDifficultyNamesTest {

	@Test
	void oldNormalAndMediumBecomeEasyAndNormal() {
		JsonObject json = JsonParser.parseString(
				"{ \"difficulties\": { \"normal\": { \"mobHealth\": 1 }, \"medium\": { \"mobHealth\": 1.5 }, \"hard\": {} } }")
				.getAsJsonObject();
		ConfigFile.renameOldDifficulties(json);
		JsonObject table = json.getAsJsonObject("difficulties");
		assertEquals(1, table.getAsJsonObject("easy").get("mobHealth").getAsDouble());
		assertEquals(1.5, table.getAsJsonObject("normal").get("mobHealth").getAsDouble());
		assertFalse(table.has("medium"));
	}

	@Test
	void newNamesStayAsTheyAre() {
		JsonObject json = JsonParser.parseString("{ \"fuel\": { \"easy\": 1.08, \"normal\": 1.04 } }").getAsJsonObject();
		ConfigFile.renameOldDifficulties(json);
		assertEquals(1.04, json.getAsJsonObject("fuel").get("normal").getAsDouble());
	}

	@Test
	void savedMediumIsNormal() {
		assertEquals(Difficulty.NORMAL, Difficulty.fromSavedKey("medium"));
		assertEquals(Difficulty.EASY, Difficulty.fromSavedKey("easy"));
	}
}
