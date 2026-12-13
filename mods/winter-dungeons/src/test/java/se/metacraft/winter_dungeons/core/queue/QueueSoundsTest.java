package se.metacraft.winter_dungeons.core.queue;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.run.PlayerMode;
import se.metacraft.winter_dungeons.core.sound.SoundCue;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;

import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class QueueSoundsTest {
	private static final int LENGTH = 600; // 30 s

	private final QueueCountdown countdown = new QueueCountdown();
	private final QueueSounds sounds = new QueueSounds();
	private final UUID alex = UUID.randomUUID();
	private final UUID sam = UUID.randomUUID();

	private QueueSnapshot zone(QueuePlayer... inZone) {
		return new QueueSnapshot(true, false, List.of(inZone), OptionalInt.empty(), LENGTH);
	}

	private QueuePlayer clean(UUID id) {
		return new QueuePlayer(id, PlayerMode.SURVIVAL);
	}

	private QueuePlayer carrier(UUID id) {
		return new QueuePlayer(id, PlayerMode.SURVIVAL, List.of("minecraft:ender_pearl"));
	}

	private List<SoundCue> tick(QueueSnapshot snapshot) {
		return sounds.tick(countdown.tick(snapshot));
	}

	private List<SoundCue> tickTimes(int times, QueueSnapshot snapshot) {
		List<SoundCue> all = new java.util.ArrayList<>();
		for (int i = 0; i < times; i++) {
			all.addAll(tick(snapshot));
		}
		return all;
	}

	@Test
	void countdownStartChimesOnceWhenSomeoneEntersAnEmptyZone() {
		assertEquals(List.of(), tick(zone()));

		assertEquals(List.of(SoundCue.of(SoundMoment.COUNTDOWN_START)), tick(zone(clean(alex))));
		assertEquals(List.of(), tickTimes(100, zone(clean(alex))));
	}

	@Test
	void aSecondPlayerJoiningDoesNotChimeAgain() {
		tick(zone(clean(alex)));

		assertEquals(List.of(), tick(zone(clean(alex), clean(sam))));
	}

	@Test
	void aDifficultyRestartIsNotANewCountdownStart() {
		tickTimes(50, zone(clean(alex)));
		countdown.restart();

		assertEquals(List.of(), tick(zone(clean(alex))));
	}

	@Test
	void countdownStartsAgainAfterTheZoneEmptied() {
		tick(zone(clean(alex)));
		tick(zone());

		assertEquals(List.of(SoundCue.of(SoundMoment.COUNTDOWN_START)), tick(zone(clean(alex))));
	}

	@Test
	void blockedSoundPlaysOnceWhenTheCountdownBecomesBlocked() {
		tickTimes(20, zone(clean(alex)));

		assertEquals(List.of(SoundCue.of(SoundMoment.COUNTDOWN_BLOCKED)), tick(zone(clean(alex), carrier(sam))));
		assertEquals(List.of(), tickTimes(200, zone(clean(alex), carrier(sam))));
	}

	@Test
	void walkingInBlockedPlaysTheBlockedSoundNotTheStartChime() {
		assertEquals(List.of(SoundCue.of(SoundMoment.COUNTDOWN_BLOCKED)), tick(zone(carrier(alex))));
	}

	@Test
	void anotherCarrierJoiningAnAlreadyBlockedZoneDoesNotRepeatIt() {
		tick(zone(carrier(alex)));

		assertEquals(List.of(), tick(zone(carrier(alex), carrier(sam))));
	}

	@Test
	void unblockingStartsTheCountdownWithTheChimeAndANewBlockSoundsAgain() {
		tick(zone(carrier(alex)));

		assertEquals(List.of(SoundCue.of(SoundMoment.COUNTDOWN_START)), tick(zone(clean(alex))));
		assertEquals(List.of(SoundCue.of(SoundMoment.COUNTDOWN_BLOCKED)), tick(zone(carrier(alex))));
	}

	@Test
	void lastFiveSecondsChimeOncePerSecondRisingInPitch() {
		List<SoundCue> cues = tickTimes(LENGTH - 1, zone(clean(alex)));

		List<SoundCue> finals = cues.stream().filter(c -> c.moment() == SoundMoment.COUNTDOWN_FINAL).toList();
		assertEquals(5, finals.size());
		for (int i = 1; i < finals.size(); i++) {
			assertTrue(finals.get(i).pitchFactor() > finals.get(i - 1).pitchFactor(), finals.toString());
		}
		assertEquals(1.0, finals.getFirst().pitchFactor(), 1e-9);
	}

	@Test
	void finalChimeRisesAWholeToneEachSecond() {
		assertEquals(1.0, QueueSounds.finalSecondPitch(5), 1e-9);
		assertEquals(Math.pow(2, 2 / 12.0), QueueSounds.finalSecondPitch(4), 1e-9);
		assertEquals(Math.pow(2, 8 / 12.0), QueueSounds.finalSecondPitch(1), 1e-9);
	}

	@Test
	void noSoundsWhileClosedOrLocked() {
		QueueSnapshot closed = new QueueSnapshot(false, false, List.of(clean(alex)), OptionalInt.empty(), LENGTH);
		QueueSnapshot locked = new QueueSnapshot(true, true, List.of(carrier(alex)), OptionalInt.empty(), LENGTH);

		assertEquals(List.of(), tickTimes(10, closed));
		assertEquals(List.of(), tickTimes(10, locked));
	}
}
