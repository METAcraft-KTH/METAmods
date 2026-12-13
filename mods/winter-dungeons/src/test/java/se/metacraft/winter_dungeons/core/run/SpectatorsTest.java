package se.metacraft.winter_dungeons.core.run;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SpectatorsTest {
	private final UUID alex = UUID.randomUUID();
	private final UUID sam = UUID.randomUUID();
	private final UUID kim = UUID.randomUUID();
	private final UUID lee = UUID.randomUUID();
	private final Spectators spectators = new Spectators();

	private static Party party(ParticipantStatus... members) {
		return new Party(List.of(members));
	}

	@Test
	void fallenParticipantWatchesTheFirstLivingParticipant() {
		Party party = party(ParticipantStatus.fallen(alex), ParticipantStatus.living(sam), ParticipantStatus.living(kim));

		assertEquals(Optional.of(sam), spectators.target(alex, party));
	}

	@Test
	void targetIsKeptWhileItIsLiving() {
		Party party = party(ParticipantStatus.fallen(alex), ParticipantStatus.living(sam), ParticipantStatus.living(kim));
		spectators.target(alex, party);
		spectators.cycle(alex, party);

		assertEquals(Optional.of(kim), spectators.target(alex, party));
	}

	@Test
	void clickCyclesToTheNextLivingParticipantAndWrapsAround() {
		Party party = party(ParticipantStatus.living(sam), ParticipantStatus.fallen(alex),
				ParticipantStatus.living(kim), ParticipantStatus.fallen(lee));
		spectators.target(alex, party);

		assertEquals(Optional.of(kim), spectators.cycle(alex, party));
		assertEquals(Optional.of(sam), spectators.cycle(alex, party));
		assertEquals(Optional.of(kim), spectators.cycle(alex, party));
	}

	@Test
	void clickWithOneLivingParticipantStaysOnThem() {
		Party party = party(ParticipantStatus.fallen(alex), ParticipantStatus.living(sam));
		spectators.target(alex, party);

		assertEquals(Optional.of(sam), spectators.cycle(alex, party));
	}

	@Test
	void whenTheTargetFallsTheSpectatorSwitchesToTheNextLivingParticipant() {
		spectators.target(alex, party(ParticipantStatus.fallen(alex), ParticipantStatus.living(sam),
				ParticipantStatus.living(kim), ParticipantStatus.living(lee)));
		spectators.cycle(alex, party(ParticipantStatus.fallen(alex), ParticipantStatus.living(sam),
				ParticipantStatus.living(kim), ParticipantStatus.living(lee)));

		Party kimFell = party(ParticipantStatus.fallen(alex), ParticipantStatus.living(sam),
				ParticipantStatus.fallen(kim), ParticipantStatus.living(lee));

		assertEquals(Optional.of(lee), spectators.target(alex, kimFell));
	}

	@Test
	void whenTheTargetGoesOfflineTheSpectatorSwitches() {
		spectators.target(alex, party(ParticipantStatus.fallen(alex), ParticipantStatus.living(sam),
				ParticipantStatus.living(kim)));

		Party samOffline = party(ParticipantStatus.fallen(alex), ParticipantStatus.offline(sam),
				ParticipantStatus.living(kim));

		assertEquals(Optional.of(kim), spectators.target(alex, samOffline));
	}

	@Test
	void noLivingParticipantMeansNoTarget() {
		Party everyoneFell = party(ParticipantStatus.fallen(alex), ParticipantStatus.fallen(sam));

		assertEquals(Optional.empty(), spectators.target(alex, everyoneFell));
		assertEquals(Optional.empty(), spectators.cycle(alex, everyoneFell));
	}

	@Test
	void forgottenSpectatorStartsAgainFromTheFirstLivingParticipant() {
		Party party = party(ParticipantStatus.fallen(alex), ParticipantStatus.living(sam), ParticipantStatus.living(kim));
		spectators.target(alex, party);
		spectators.cycle(alex, party);

		spectators.forget(alex);

		assertEquals(Optional.of(sam), spectators.target(alex, party));
	}
}
