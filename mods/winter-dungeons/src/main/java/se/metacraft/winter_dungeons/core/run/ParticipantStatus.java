package se.metacraft.winter_dungeons.core.run;

import java.util.UUID;

/**
 * A Participant's state right now, as the Minecraft layer sees it (SPEC.md section 4). Game mode is
 * deliberately not part of it: an admin changing a Participant's game mode doesn't change whether they are living.
 *
 * @param online connected to the server
 * @param fallen took a killing blow during this Run (the saved fallen flag)
 */
public record ParticipantStatus(UUID id, boolean online, boolean fallen) {

	/**
	 * The one definition of a <b>living</b> Participant: online and not fallen. Only living Participants fire
	 * Triggers, can be spectated and keep the Run from ending as Defeated.
	 */
	public boolean living() {
		return online && !fallen;
	}

	public static ParticipantStatus living(UUID id) {
		return new ParticipantStatus(id, true, false);
	}

	public static ParticipantStatus fallen(UUID id) {
		return new ParticipantStatus(id, true, true);
	}

	public static ParticipantStatus offline(UUID id) {
		return new ParticipantStatus(id, false, false);
	}
}
