package se.metacraft.winter_dungeons.mc.dungeon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.metacraft.winter_dungeons.core.dungeon.BossPoint;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.*;

class DungeonStoreTest {
	private static final String OVERWORLD = "minecraft:overworld";

	@TempDir
	Path worldDungeonsDir;

	@Test
	void savedDungeonIsLoadedBackWithEverySetting() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setBaseTimeMinutes(20);
		winter.setMaxPlayers(OptionalInt.of(6));
		winter.setQueuePos1(new BlockLocation(OVERWORLD, 10, 64, 10));
		winter.setQueuePos2(new BlockLocation(OVERWORLD, 14, 66, -12));
		winter.setStart(new Point(OVERWORLD, 120.7, 64.0, -39.2, 90.5f, -12.25f));
		winter.setExit(new Point("minecraft:the_nether", -3.5, 70.0, 8.5, 0f, 10f));
		winter.setBoard(new BlockLocation(OVERWORLD, 12, 64, -9));

		new DungeonStore(worldDungeonsDir).save(winter);
		DungeonStore.LoadResult loaded = new DungeonStore(worldDungeonsDir).loadAll();

		assertEquals(List.of(), loaded.problems());
		assertEquals(1, loaded.dungeons().size());
		Dungeon back = loaded.dungeons().getFirst();
		assertEquals("Winter", back.name());
		assertFalse(back.isOpen());
		assertEquals(20, back.baseTimeMinutes());
		assertEquals(OptionalInt.of(6), back.maxPlayers());
		assertEquals(new BlockLocation(OVERWORLD, 10, 64, 10), back.queuePos1());
		assertEquals(new BlockLocation(OVERWORLD, 14, 66, -12), back.queuePos2());
		assertEquals(new Point(OVERWORLD, 120.7, 64.0, -39.2, 90.5f, -12.25f), back.start());
		assertEquals(new Point("minecraft:the_nether", -3.5, 70.0, 8.5, 0f, 10f), back.exit());
		assertEquals(new BlockLocation(OVERWORLD, 12, 64, -9), back.board());
	}

	@Test
	void fileWrittenBeforeTheBoardExistedLoadsWithoutOne() throws Exception {
		Files.createDirectories(worldDungeonsDir);
		Files.writeString(worldDungeonsDir.resolve("Winter.json"), "{\"formatVersion\": 1, \"name\": \"Winter\"}");

		DungeonStore.LoadResult loaded = new DungeonStore(worldDungeonsDir).loadAll();

		assertEquals(List.of(), loaded.problems());
		assertNull(loaded.dungeons().getFirst().board());
	}

	@Test
	void eachDungeonIsItsOwnJsonFile() {
		DungeonStore store = new DungeonStore(worldDungeonsDir);

		store.save(new Dungeon("Winter"));
		store.save(new Dungeon("Desert"));

		assertTrue(Files.isRegularFile(worldDungeonsDir.resolve("Winter.json")));
		assertTrue(Files.isRegularFile(worldDungeonsDir.resolve("Desert.json")));
	}

	@Test
	void freshDungeonRoundTripsWithUnsetParts() {
		new DungeonStore(worldDungeonsDir).save(new Dungeon("Winter"));

		Dungeon back = new DungeonStore(worldDungeonsDir).loadAll().dungeons().getFirst();

		assertEquals(DungeonInfo.describe(new Dungeon("Winter")), DungeonInfo.describe(back));
	}

	@Test
	void deleteRemovesTheFile() {
		DungeonStore store = new DungeonStore(worldDungeonsDir);
		store.save(new Dungeon("Winter"));

		store.delete("Winter");

		assertFalse(Files.exists(worldDungeonsDir.resolve("Winter.json")));
		assertTrue(store.loadAll().dungeons().isEmpty());
	}

	@Test
	void missingFolderLoadsNothing() {
		DungeonStore.LoadResult loaded = new DungeonStore(worldDungeonsDir.resolve("absent")).loadAll();

		assertTrue(loaded.dungeons().isEmpty());
		assertTrue(loaded.problems().isEmpty());
	}

	@Test
	void brokenFileIsSkippedAndReported() throws Exception {
		DungeonStore store = new DungeonStore(worldDungeonsDir);
		store.save(new Dungeon("Winter"));
		Files.writeString(worldDungeonsDir.resolve("Broken.json"), "{ not json");

		DungeonStore.LoadResult loaded = store.loadAll();

		assertEquals(List.of("Winter"), loaded.dungeons().stream().map(Dungeon::name).toList());
		assertEquals(1, loaded.problems().size());
		assertTrue(loaded.problems().getFirst().startsWith("Broken.json: "), loaded.problems().getFirst());
	}

	@Test
	void triggersAndSpawnPointsAreSavedWithTheirNumbers() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setTriggerPos1("Hall", new BlockLocation(OVERWORLD, 0, 64, 0));
		winter.setTriggerPos2("Hall", new BlockLocation(OVERWORLD, 4, 66, 4));
		winter.setTriggerPos2("attic", new BlockLocation(OVERWORLD, 9, 80, 9));
		winter.addSpawnPoint("start", "minecraft:zombie", 3, new Point(OVERWORLD, 1.5, 64, -1.5, 90f, 0f));
		winter.addSpawnPoint("Hall", "minecraft:skeleton", 2, new Point(OVERWORLD, 2, 64, 2, 0f, 0f));
		winter.addSpawnPoint("crypt", "minecraft:husk", 1, new Point("minecraft:the_nether", 7, 30, 7, 0f, 0f));
		winter.removeSpawnPoint(2);

		new DungeonStore(worldDungeonsDir).save(winter);
		Dungeon back = new DungeonStore(worldDungeonsDir).loadAll().dungeons().getFirst();

		assertEquals(winter.triggers(), back.triggers());
		assertEquals(winter.spawnPoints(), back.spawnPoints());
		assertEquals(4, back.addSpawnPoint("start", "minecraft:zombie", 1, new Point(OVERWORLD, 0, 0, 0, 0f, 0f)).number());
	}

	@Test
	void fileWrittenBeforeTriggersExistedLoadsWithNone() throws Exception {
		Files.createDirectories(worldDungeonsDir);
		Files.writeString(worldDungeonsDir.resolve("Winter.json"), "{\"formatVersion\": 1, \"name\": \"Winter\"}");

		Dungeon back = new DungeonStore(worldDungeonsDir).loadAll().dungeons().getFirst();

		assertEquals(List.of(), back.triggers());
		assertEquals(List.of(), back.spawnPoints());
		assertNull(back.bossPoint());
	}

	@Test
	void bossPointIsSaved() throws DungeonException {
		Dungeon winter = new Dungeon("Winter");
		winter.setBossPoint("throne", new Point(OVERWORLD, 5.5, 70, -3.5, 180f, 10f));

		new DungeonStore(worldDungeonsDir).save(winter);
		Dungeon back = new DungeonStore(worldDungeonsDir).loadAll().dungeons().getFirst();

		assertEquals(new BossPoint("throne", new Point(OVERWORLD, 5.5, 70, -3.5, 180f, 10f)), back.bossPoint());
	}
}
