package se.metacraft.winter_dungeons.core.run;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PartyTest {
	private final UUID alex = UUID.randomUUID();
	private final UUID sam = UUID.randomUUID();
	private final UUID kim = UUID.randomUUID();

	@Test
	void livingMeansOnlineAndNotFallenWhateverTheGameMode() {
		// Status carries no game mode: an admin's /gamemode spectator on Sam doesn't change whether Sam is living.
		Party party = new Party(List.of(
				new ParticipantStatus(alex, true, true),
				new ParticipantStatus(sam, true, false),
				new ParticipantStatus(kim, false, false)));

		assertEquals(List.of(sam), party.living());
	}
}
