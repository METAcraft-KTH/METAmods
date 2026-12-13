package se.metacraft.winter_dungeons.core.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.mc.config.ConfigFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class GradientSchemeTest {
	private static final List<String> CHRISTMAS_STOPS = List.of("#E3262E", "#F5C542", "#2E9E44");

	@TempDir
	Path configDir;

	@Test
	void shippedChristmasSchemeHasABoldRedGoldGreenName() {
		ColourScheme christmas = ColourSchemes.shipped().of("christmas");

		assertEquals(Optional.of(NameGradient.of(CHRISTMAS_STOPS)), christmas.nameGradient());
		assertTrue(christmas.bold());
		assertEquals("#3FA34D", christmas.label());
		assertEquals("white", christmas.value());
	}

	@Test
	void defaultAndWinterStayPlainSingleColours() {
		ColourSchemes shipped = ColourSchemes.shipped();

		assertEquals(new ColourScheme("gold", "gray", "white"), shipped.of("default"));
		assertEquals(new ColourScheme("aqua", "dark_aqua", "white"), shipped.of("winter"));
		assertEquals(Optional.empty(), shipped.of("winter").nameGradient());
		assertFalse(shipped.of("winter").bold());
		assertEquals(List.of("default", "winter", "christmas"), shipped.names());
	}

	@Test
	void aGradientSchemeCanBeDefinedInTheConfig() throws Exception {
		Path path = write("{ \"schemes\": { \"sunset\": { \"name\": [\"#FF0000\", \"#0000FF\"], \"bold\": true,"
				+ " \"label\": \"gray\", \"value\": \"white\" } } }");

		ColourScheme sunset = new ConfigFile(path, sound -> true).load().schemes().of("sunset");

		assertEquals(Optional.of(NameGradient.of(List.of("#FF0000", "#0000FF"))), sunset.nameGradient());
		assertTrue(sunset.bold());
	}

	@Test
	void aSingleColourNameCanBeBoldToo() throws Exception {
		Path path = write("{ \"schemes\": { \"lava\": { \"name\": \"red\", \"bold\": true,"
				+ " \"label\": \"gold\", \"value\": \"white\" } } }");

		ColourScheme lava = new ConfigFile(path, sound -> true).load().schemes().of("lava");

		assertEquals("red", lava.name());
		assertTrue(lava.bold());
		assertEquals(Optional.empty(), lava.nameGradient());
	}

	@Test
	void oldSingleColourSchemesStillLoadAsNotBold() throws Exception {
		Path path = write("{ \"schemes\": { \"lava\": { \"name\": \"red\", \"label\": \"gold\", \"value\": \"white\" } } }");

		assertEquals(new ColourScheme("red", "gold", "white"), new ConfigFile(path, sound -> true).load().schemes().of("lava"));
	}

	@Test
	void aGradientWithOneColourIsRefused() throws Exception {
		Path path = write("{ \"schemes\": { \"sunset\": { \"name\": [\"#FF0000\"], \"label\": \"gray\", \"value\": \"white\" } } }");

		DungeonException e = assertThrows(DungeonException.class, () -> new ConfigFile(path, sound -> true).load());

		assertEquals("dungeons.json is invalid: scheme sunset: a name gradient needs at least 2 colours", e.getMessage());
	}

	@Test
	void aGradientWithANonHexColourIsRefused() throws Exception {
		Path path = write("{ \"schemes\": { \"sunset\": { \"name\": [\"#FF0000\", \"gold\"], \"label\": \"gray\","
				+ " \"value\": \"white\" } } }");

		DungeonException e = assertThrows(DungeonException.class, () -> new ConfigFile(path, sound -> true).load());

		assertEquals("dungeons.json is invalid: scheme sunset: gradient colour \"gold\" is not #RRGGBB", e.getMessage());
	}

	@Test
	void theCreatedFileReadsBackWithTheChristmasGradient() throws DungeonException {
		ConfigFile file = new ConfigFile(configDir.resolve("dungeons.json"), sound -> true);
		file.load();

		assertEquals(ColourSchemes.shipped(), file.load().schemes());
	}

	private Path write(String json) throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, json);
		return path;
	}
}
