package se.metacraft.winter_dungeons.core.run;

import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.UUID;

/**
 * What is saved on a Participant's player data for the duration of a Run (SPEC.md section 10):
 * enough to send them out even if they were offline when the Run ended. Cleared once they are out.
 *
 * @param savedMode game mode before the Run, restored at the end
 * @param exit      the Exit Point as it was at Run start
 * @param fallen    took a killing blow and is spectating
 */
public record ParticipantState(UUID runId, PlayerMode savedMode, Point exit, boolean fallen) {

	/** The same Run data with the fallen flag set. */
	public ParticipantState fall() {
		return new ParticipantState(runId, savedMode, exit, true);
	}

	/** The same Run data with the fallen flag cleared (respawned). */
	public ParticipantState revive() {
		return new ParticipantState(runId, savedMode, exit, false);
	}
}
