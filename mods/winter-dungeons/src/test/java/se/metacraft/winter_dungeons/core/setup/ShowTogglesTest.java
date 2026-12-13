package se.metacraft.winter_dungeons.core.setup;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ShowTogglesTest {
	private static final UUID ALEX = UUID.randomUUID();
	private static final UUID SAM = UUID.randomUUID();

	@Test
	void showTogglesOnThenOffForThatAdminOnly() {
		ShowToggles toggles = new ShowToggles();

		assertTrue(toggles.toggle(ALEX, "Winter"));
		assertEquals(List.of("Winter"), toggles.shownTo(ALEX));
		assertEquals(List.of(), toggles.shownTo(SAM));

		assertFalse(toggles.toggle(ALEX, "winter"));
		assertEquals(List.of(), toggles.shownTo(ALEX));
		assertEquals(Set.of(), toggles.admins());
	}

	@Test
	void anAdminCanShowSeveralDungeons() {
		ShowToggles toggles = new ShowToggles();
		toggles.toggle(ALEX, "Winter");
		toggles.toggle(ALEX, "Crypt");
		toggles.toggle(SAM, "Crypt");

		assertEquals(List.of("Winter", "Crypt"), toggles.shownTo(ALEX));
		assertEquals(Set.of(ALEX, SAM), toggles.admins());
	}

	@Test
	void loggingOutTurnsEverythingOffForThatAdmin() {
		ShowToggles toggles = new ShowToggles();
		toggles.toggle(ALEX, "Winter");
		toggles.toggle(SAM, "Winter");

		toggles.forget(ALEX);

		assertEquals(List.of(), toggles.shownTo(ALEX));
		assertEquals(Set.of(SAM), toggles.admins());
		assertTrue(toggles.toggle(ALEX, "Winter"), "showing again after logging back in starts from off");
	}

	@Test
	void aDeletedDungeonStopsBeingShown() {
		ShowToggles toggles = new ShowToggles();
		toggles.toggle(ALEX, "Winter");
		toggles.toggle(ALEX, "Crypt");

		toggles.dungeonDeleted("WINTER");

		assertEquals(List.of("Crypt"), toggles.shownTo(ALEX));
	}
}
