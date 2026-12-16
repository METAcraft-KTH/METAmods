package se.metacraft.winter_dungeons.core.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.metacraft.winter_dungeons.core.bridge.BridgeConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawDistances;
import se.metacraft.winter_dungeons.core.maze.MazeConfig;
import se.metacraft.winter_dungeons.core.maze.MazeDifficulty;
import se.metacraft.winter_dungeons.core.rails.RailsConfig;
import se.metacraft.winter_dungeons.core.room.RoomParty;
import se.metacraft.winter_dungeons.core.room.RoomsConfig;
import se.metacraft.winter_dungeons.mc.config.ConfigFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RoomsConfigTest {
	@TempDir
	Path configDir;

	private RoomsConfig load(String json) throws Exception {
		Path path = configDir.resolve("dungeons.json");
		Files.writeString(path, json);
		return new ConfigFile(path, sound -> true).load().rooms();
	}

	@Test
	void theDefaultTableIsTheSpecs() {
		RoomsConfig rooms = DungeonsConfig.defaults().rooms();

		assertEquals(new RoomParty(4, 0.6, 4, 0.5, 4), rooms.party(1));
		assertEquals(new RoomParty(6, 0.8, 6, 0.75, 4), rooms.party(2));
		assertEquals(new RoomParty(8, 1.0, 9, 1.0, 4), rooms.party(3));
		assertEquals(new RoomParty(10, 1.3, 11, 1.0, 4), rooms.party(4));
		assertEquals(new RoomParty(12, 1.6, 13, 1.0, 4), rooms.party(5));
		assertEquals(new RoomParty(14, 1.9, 15, 1.0, 4), rooms.party(6));
		assertEquals(4.0, rooms.checkpointDamage());
		assertEquals(8, rooms.presentSpacing());
	}

	@Test
	void biggerPartiesUseTheLastRow() {
		assertEquals(new RoomParty(14, 1.9, 15, 1.0, 4), DungeonsConfig.defaults().rooms().party(7));
		assertEquals(new RoomParty(14, 1.9, 15, 1.0, 4), DungeonsConfig.defaults().rooms().party(100));
	}

	@Test
	void theConfigFileHoldsTheTable() throws Exception {
		new ConfigFile(configDir.resolve("dungeons.json"), sound -> true).load();

		String written = Files.readString(configDir.resolve("dungeons.json"));

		assertTrue(written.contains("\"rooms\""));
		assertTrue(written.contains("\"farthestOrnament\": 0.75"));
		assertTrue(written.contains("\"checkpointDamage\": 4.0"));
		assertTrue(written.contains("\"jigsawShuffle\""));
		assertTrue(written.contains("\"presentSpacing\": 8.0"));
	}

	@Test
	void aConfigFromBeforeRoomsUsesTheDefaults() throws Exception {
		assertEquals(RoomsConfig.defaults(), load("{ \"countdownSeconds\": 10 }"));
	}

	@Test
	void theTableCanBeEdited() throws Exception {
		RoomsConfig rooms = load("{ \"rooms\": { \"checkpointDamage\": 2, \"presentSpacing\": 12, \"players\": ["
				+ " { \"chests\": 3, \"snowmanHealth\": 0.5, \"ornaments\": 2, \"farthestOrnament\": 0.25, \"presents\": 1 } ] } }");

		assertEquals(new RoomsConfig(List.of(new RoomParty(3, 0.5, 2, 0.25, 1)), 2.0,
				RoomsConfig.defaults().jigsaws(), RailsConfig.defaults(), BridgeConfig.defaults(), MazeConfig.defaults(), 12), rooms);
		assertEquals(new RoomParty(3, 0.5, 2, 0.25, 1), rooms.party(3));
	}

	@Test
	void theMazesNumbersCanBeEdited() throws Exception {
		MazeConfig maze = load("{ \"rooms\": { \"maze\": { \"mobHidden\": 5, \"roomMobs\": 4, \"difficulties\":"
				+ " { \"hard\": { \"extraOrnaments\": 3 } } } } }").maze();
		Map<Difficulty, MazeDifficulty> difficulties = new EnumMap<>(MazeConfig.defaultDifficulties());
		difficulties.put(Difficulty.HARD, new MazeDifficulty(0, 1, 3));
		assertEquals(new MazeConfig(difficulties, 20, 10, 16, 24, 5, 4), maze);
	}

	/** User, 2026-12-05: the difficulty makes the maze harder, and Normal can't be made too easy. */
	@Test
	void harderMazesAndNoEasyNormal() throws Exception {
		MazeConfig maze = RoomsConfig.defaults().maze();
		assertTrue(maze.difficulty(Difficulty.EASY).loops() > maze.difficulty(Difficulty.NORMAL).loops());
		assertTrue(maze.difficulty(Difficulty.NORMAL).loops() > maze.difficulty(Difficulty.HARD).loops());
		assertTrue(maze.difficulty(Difficulty.EASY).extraOrnaments() < maze.difficulty(Difficulty.HARD).extraOrnaments());
		assertEquals(0.75, maze.difficulty(Difficulty.EASY).farthestOrnament(0.5));
		assertThrows(DungeonException.class,
				() -> load("{ \"rooms\": { \"maze\": { \"difficulties\": { \"normal\": { \"loops\": 0.5 } } } } }"));
		assertThrows(DungeonException.class,
				() -> load("{ \"rooms\": { \"maze\": { \"difficulties\": { \"normal\": { \"ornamentReach\": 0.1 } } } } }"));
	}

	@Test
	void theBridgesNumbersAreTheSpecsAndCanBeEdited() throws Exception {
		assertEquals(new BridgeConfig(40, 6, 1.5, 3, 2.6, 0.7, 0.3, 1.2, 45, 1, 2.2, 0.012, 0.02, 0.5, 120, 60, 64),
				RoomsConfig.defaults().bridge());
		assertEquals(new BridgeConfig(50, 6, 1.5, 3, 2.6, 0.7, 0.3, 1.2, 45, 1, 2.2, 0.012, 0.02, 0.5, 100, 60, 64),
				load("{ \"rooms\": { \"bridge\": { \"health\": 50, \"barrageTicks\": 100 } } }").bridge());
		new ConfigFile(configDir.resolve("new.json"), sound -> true).load();
		assertTrue(Files.readString(configDir.resolve("new.json")).contains("\"shortestBarrageTicks\": 60"));
	}

	@Test
	void howFarJigsawsAreShuffledIsTheSpecsAndCanBeEdited() throws Exception {
		assertEquals(new JigsawDistances(12, 20), RoomsConfig.defaults().jigsaws(Difficulty.EASY));
		assertEquals(new JigsawDistances(16, 26), RoomsConfig.defaults().jigsaws(Difficulty.NORMAL));
		assertEquals(new JigsawDistances(20, 32), RoomsConfig.defaults().jigsaws(Difficulty.HARD));

		RoomsConfig rooms = load("{ \"rooms\": { \"jigsawShuffle\": { \"medium\": { \"4x4\": 5 }, \"hard\": { \"5x5\": 46 } } } }");

		assertEquals(new JigsawDistances(12, 20), rooms.jigsaws(Difficulty.EASY));
		assertEquals(new JigsawDistances(5, 26), rooms.jigsaws(Difficulty.NORMAL));
		assertEquals(new JigsawDistances(20, 46), rooms.jigsaws(Difficulty.HARD));
	}

	@Test
	void aBrokenTableIsRefused() {
		for (String rooms : List.of(
				"\"players\": []",
				"\"players\": [ { \"chests\": 3 } ]",
				"\"players\": [ { \"chests\": 0, \"snowmanHealth\": 1, \"ornaments\": 2, \"farthestOrnament\": 1, \"presents\": 1 } ]",
				"\"players\": [ { \"chests\": 1, \"snowmanHealth\": 0, \"ornaments\": 2, \"farthestOrnament\": 1, \"presents\": 1 } ]",
				"\"players\": [ { \"chests\": 1, \"snowmanHealth\": 1, \"ornaments\": 0, \"farthestOrnament\": 1, \"presents\": 1 } ]",
				"\"players\": [ { \"chests\": 1, \"snowmanHealth\": 1, \"ornaments\": 2, \"farthestOrnament\": 1.5, \"presents\": 1 } ]",
				"\"players\": [ { \"chests\": 1, \"snowmanHealth\": 1, \"ornaments\": 2, \"farthestOrnament\": 1, \"presents\": -1 } ]",
				"\"jigsawShuffle\": { \"hard\": { \"4x4\": 0 } }",
				"\"jigsawShuffle\": { \"hard\": { \"4x4\": 25 } }",
				"\"jigsawShuffle\": { \"normal\": { \"5x5\": 47 } }",
				"\"bridge\": { \"health\": 0 }",
				"\"bridge\": { \"spread\": -1 }",
				"\"bridge\": { \"throwSpeed\": 0 }",
				"\"bridge\": { \"reach\": 500 }",
				"\"bridge\": { \"barrageTicks\": 0 }",
				"\"bridge\": { \"wakeDistance\": 0 }",
				"\"maze\": { \"roomMobs\": 15 }",
				"\"maze\": { \"mobRange\": 8 }",
				"\"maze\": { \"mobSpacing\": -1 }",
				"\"checkpointDamage\": -1")) {
			DungeonException e = assertThrows(DungeonException.class, () -> load("{ \"rooms\": { " + rooms + " } }"), rooms);
			assertTrue(e.getMessage().startsWith("dungeons.json is invalid: rooms."), e.getMessage());
		}
	}
}
