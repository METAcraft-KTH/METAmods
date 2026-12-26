package se.metacraft.winter_dungeons.core.room;

import se.metacraft.winter_dungeons.core.bridge.BridgeConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawDistances;
import se.metacraft.winter_dungeons.core.maze.MazeConfig;
import se.metacraft.winter_dungeons.core.rails.RailsConfig;

import java.util.List;
import java.util.Map;

/**
 * {@code rooms} in {@code config/dungeons.json} (SPEC.md section 16).
 *
 * @param players          one row for 1 player, one for 2, ...; never empty
 * @param checkpointDamage health it costs to be sent back to a checkpoint
 * @param jigsaws          how far from solved the jigsaws start, for every Difficulty
 * @param rails            Room 1
 * @param bridge           Room 2
 * @param maze             Room 3
 * @param presentSpacing   how far apart presents on reachable spots are, if there is room
 */
public record RoomsConfig(List<RoomParty> players, double checkpointDamage,
		Map<Difficulty, JigsawDistances> jigsaws, RailsConfig rails, BridgeConfig bridge, MazeConfig maze,
		double presentSpacing) {

	public RoomsConfig {
		players = List.copyOf(players);
		jigsaws = Map.copyOf(jigsaws);
	}

	public static RoomsConfig defaults() {
		return new RoomsConfig(List.of(
				new RoomParty(4, 0.6, 4, 0.5, 4),
				new RoomParty(6, 0.8, 6, 0.75, 4),
				new RoomParty(8, 1.0, 9, 1.0, 4),
				new RoomParty(10, 1.3, 11, 1.0, 4),
				new RoomParty(12, 1.6, 13, 1.0, 4),
				new RoomParty(14, 1.9, 15, 1.0, 4)), 4,
				Map.of(Difficulty.EASY, new JigsawDistances(12, 20), Difficulty.NORMAL, new JigsawDistances(16, 26),
						Difficulty.HARD, new JigsawDistances(20, 32)), RailsConfig.defaults(),
				BridgeConfig.defaults(), MazeConfig.defaults(), 8);
	}

	public JigsawDistances jigsaws(Difficulty difficulty) {
		return jigsaws.get(difficulty);
	}

	/** The most presents per Room any party gets. */
	public int mostPresents() {
		return players.stream().mapToInt(RoomParty::presents).max().orElseThrow();
	}

	/** The row for this many Participants at Run start; bigger parties use the last row. */
	public RoomParty party(int size) {
		return players.get(Math.clamp(size, 1, players.size()) - 1);
	}
}
