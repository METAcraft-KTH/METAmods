package se.metacraft.winter_dungeons.core.queue;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.run.EndCause;
import se.metacraft.winter_dungeons.core.util.Clock;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** The wait before playing the same Dungeon again (SPEC.md section 2). */
class CooldownsTest {
	private static final long END = 1_000_000_000L;
	private static final long MINUTE = 60_000;

	private final UUID alex = UUID.randomUUID();
	private final UUID sam = UUID.randomUUID();
	private final Cooldowns cooldowns = new Cooldowns(List.of());

	private String left(String dungeon, UUID player, long now) {
		return Clock.format(cooldowns.ticksLeft(dungeon, player, now, 15));
	}

	@Test
	void whoPlayedWaitsFifteenMinutesForThatDungeon() {
		assertTrue(cooldowns.runEnded("Winter", List.of(alex), EndCause.VICTORY, END, 15));

		assertEquals("15:00", left("Winter", alex, END));
		assertEquals("5:00", left("winter", alex, END + 10 * MINUTE));
		assertEquals("0:01", left("Winter", alex, END + 15 * MINUTE - 1));
		assertEquals(0, cooldowns.ticksLeft("Winter", alex, END + 15 * MINUTE, 15));
		assertEquals("0:00", left("Winter", sam, END), "Sam didn't play");
		assertEquals("0:00", left("Spring", alex, END), "another Dungeon");
	}

	@Test
	void losingCountsButACancelledRunDoesNot() {
		assertFalse(cooldowns.runEnded("Winter", List.of(alex), EndCause.CANCELLED, END, 15));
		assertEquals("0:00", left("Winter", alex, END));
		cooldowns.runEnded("Winter", List.of(alex), EndCause.DEFEATED, END, 15);
		cooldowns.runEnded("Winter", List.of(sam), EndCause.TIME_UP, END, 15);
		assertEquals("15:00", left("Winter", alex, END));
		assertEquals("15:00", left("Winter", sam, END));
	}

	@Test
	void aChangedLengthCountsAtOnce() {
		cooldowns.runEnded("Winter", List.of(alex), EndCause.VICTORY, END, 15);
		assertEquals(0, cooldowns.ticksLeft("Winter", alex, END, 0), "0 turns it off");
		assertEquals("30:00", Clock.format(cooldowns.ticksLeft("Winter", alex, END, 30)));
	}

	@Test
	void whoseWaitIsOverIsForgottenAndClocksPutBackDontMakeItLonger() {
		cooldowns.runEnded("Winter", List.of(alex), EndCause.VICTORY, END, 15);
		assertEquals("15:00", left("Winter", alex, END - 60 * MINUTE));
		cooldowns.runEnded("Winter", List.of(sam), EndCause.VICTORY, END + 20 * MINUTE, 15);
		assertEquals(List.of(new Cooldowns.Played("Winter", sam, END + 20 * MINUTE)), cooldowns.all());
	}
}
