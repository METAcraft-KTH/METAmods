package se.metacraft.winter_dungeons.core.run;

import java.util.List;
import java.util.UUID;

/** A Run's Participants right now, in Run order (the order they joined). */
public record Party(List<ParticipantStatus> members) {

	public Party {
		members = List.copyOf(members);
	}

	/** The living Participants (see {@link ParticipantStatus#living()}), in Run order. */
	public List<UUID> living() {
		return members.stream().filter(ParticipantStatus::living).map(ParticipantStatus::id).toList();
	}

	public boolean noneLiving() {
		return living().isEmpty();
	}
}
