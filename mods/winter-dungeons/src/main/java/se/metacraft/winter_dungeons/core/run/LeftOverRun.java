package se.metacraft.winter_dungeons.core.run;

import java.util.List;
import java.util.UUID;

/** A Run found still active in world data at startup (the server stopped or crashed during it). */
public record LeftOverRun(UUID runId, String dungeonName, List<UUID> participants) {
	public LeftOverRun {
		participants = List.copyOf(participants);
	}
}
