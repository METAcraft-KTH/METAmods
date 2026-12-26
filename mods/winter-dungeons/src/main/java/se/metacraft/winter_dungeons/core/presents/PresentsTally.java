package se.metacraft.winter_dungeons.core.presents;

import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.run.Run;

import java.util.List;
import java.util.UUID;

/**
 * The presents of one Run as far as they are worth recording (SPEC.md section 16).
 *
 * @param offered  how many there were to find
 * @param carried  collected, but not turned in
 * @param turnedIn turned in at the christmas tree
 */
public record PresentsTally(UUID runId, String dungeon, Difficulty difficulty, List<UUID> participants, int offered,
		int carried, int turnedIn) {
	public PresentsTally {
		participants = List.copyOf(participants);
	}

	public static PresentsTally of(Run run, PresentsRun presents) {
		return new PresentsTally(run.id(), run.dungeonName(), run.difficulty(), run.participants(), presents.offered(),
				presents.carried(), presents.turnedIn());
	}
}
