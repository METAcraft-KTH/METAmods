package se.metacraft.winter_dungeons.core.dungeon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.metacraft.winter_dungeons.core.board.BoardSign;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.InfoLine;
import se.metacraft.winter_dungeons.mc.dungeon.DungeonStore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class DungeonDisplayNameTest {
	@TempDir
	Path worldDungeonsDir;

	@Test
	void withoutADisplayNamePlayersSeeTheDungeonName() {
		Dungeon winter = new Dungeon("Winter");

		assertEquals("Winter", winter.displayName());
		assertEquals(Optional.empty(), winter.customDisplayName());
	}

	@Test
	void displayNameMayContainSpaces() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");

		winter.setDisplayName("Christmas Mayhem");

		assertEquals("Christmas Mayhem", winter.displayName());
		assertEquals("Winter", winter.name());
	}

	@Test
	void surroundingSpacesAreTrimmed() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");

		winter.setDisplayName("  Christmas Mayhem ");

		assertEquals("Christmas Mayhem", winter.displayName());
	}

	@Test
	void thirtyTwoCharactersAreAllowed() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		String longest = "A".repeat(32);

		winter.setDisplayName(longest);

		assertEquals(longest, winter.displayName());
	}

	@Test
	void longerDisplayNameIsRefused() {
		Dungeon winter = new Dungeon("Winter");

		DungeonException e = assertThrows(DungeonException.class, () -> winter.setDisplayName("A".repeat(33)));

		assertEquals("Display name can be at most 32 characters (that one has 33)", e.getMessage());
		assertEquals("Winter", winter.displayName());
	}

	@Test
	void blankDisplayNameIsRefused() {
		Dungeon winter = new Dungeon("Winter");

		DungeonException e = assertThrows(DungeonException.class, () -> winter.setDisplayName("   "));

		assertEquals("Display name can't be empty", e.getMessage());
	}

	@Test
	void formattingCodesAreRefused() {
		Dungeon winter = new Dungeon("Winter");

		DungeonException e = assertThrows(DungeonException.class, () -> winter.setDisplayName("§cRed"));

		assertEquals("Display name can't contain §", e.getMessage());
	}

	@Test
	void resetGoesBackToTheDungeonName() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setDisplayName("Christmas Mayhem");

		winter.resetDisplayName();

		assertEquals("Winter", winter.displayName());
		assertEquals(Optional.empty(), winter.customDisplayName());
	}

	@Test
	void displayNameIsSavedAndLoadedBack() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setDisplayName("Christmas Mayhem");

		new DungeonStore(worldDungeonsDir).save(winter);

		assertEquals("Christmas Mayhem",
				new DungeonStore(worldDungeonsDir).loadAll().dungeons().getFirst().displayName());
	}

	@Test
	void fileWithoutADisplayNameLoadsWithTheDungeonName() throws Exception {
		Files.createDirectories(worldDungeonsDir);
		Files.writeString(worldDungeonsDir.resolve("Winter.json"), "{\"formatVersion\": 1, \"name\": \"Winter\"}");

		Dungeon loaded = new DungeonStore(worldDungeonsDir).loadAll().dungeons().getFirst();

		assertEquals("Winter", loaded.displayName());
		assertEquals(Optional.empty(), loaded.customDisplayName());
	}

	@Test
	void infoShowsTheDisplayName() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setDisplayName("Christmas Mayhem");

		assertTrue(DungeonInfo.describe(winter).contains(new InfoLine("Display name", "Christmas Mayhem")));
	}

	@Test
	void infoSaysWhenThereIsNoDisplayName() {
		assertTrue(DungeonInfo.describe(new Dungeon("Winter"))
				.contains(new InfoLine("Display name", "Winter (not set)")));
	}

	@Test
	void boardSignAndBookShowTheDisplayName() throws DungeonException {
		Dungeons dungeons = new Dungeons();
		Dungeon winter = dungeons.create("Winter");
		dungeons.placeBoard(winter, new BlockLocation("minecraft:overworld", 0, 64, 0));
		winter.setDisplayName("Christmas Mayhem");

		BoardSign sign = BoardSign.of(winter).orElseThrow();

		assertEquals(new BoardSign.Part(BoardSign.Role.NAME, "Christmas Mayhem"), sign.lines().getFirst().getFirst());
		assertEquals("Christmas Mayhem", BoardSign.bookTitle(winter));
	}
}
