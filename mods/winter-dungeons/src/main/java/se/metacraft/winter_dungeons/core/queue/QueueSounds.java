package se.metacraft.winter_dungeons.core.queue;

import se.metacraft.winter_dungeons.core.sound.SoundCue;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;

import java.util.List;

/**
 * One Dungeon's Queue Zone sounds (SPEC.md section 13), worked out from consecutive {@link QueueStatus}es.
 * Edge-triggered: the start chime plays when a countdown begins (not when a difficulty change restarts it),
 * the blocked note once when the zone becomes blocked, and a rising chime on each of the last 5 seconds.
 * Never saved, like the countdown.
 */
public final class QueueSounds {
	/** Each of the last 5 seconds is this many semitones higher than the one before (a whole tone). */
	private static final int SEMITONES_PER_SECOND = 2;
	private static final int FINAL_SECONDS = 5;

	private QueueStatus.Phase previous = QueueStatus.Phase.EMPTY;

	/** The sounds for this tick's status, heard by the zone's players. */
	public List<SoundCue> tick(QueueStatus status) {
		QueueStatus.Phase was = previous;
		QueueStatus.Phase now = status.phase();
		previous = now;
		if (now == QueueStatus.Phase.BLOCKED && was != QueueStatus.Phase.BLOCKED) {
			return List.of(SoundCue.of(SoundMoment.COUNTDOWN_BLOCKED));
		}
		if (now == QueueStatus.Phase.COUNTING && was != QueueStatus.Phase.COUNTING
				&& was != QueueStatus.Phase.PREPARING) {
			return List.of(SoundCue.of(SoundMoment.COUNTDOWN_START));
		}
		if (status.click()) {
			return List.of(new SoundCue(SoundMoment.COUNTDOWN_FINAL, finalSecondPitch(status.secondsLeft())));
		}
		return List.of();
	}

	/** Pitch factor of the final chime with this many seconds left: 1 at 5 s, a whole tone higher each second. */
	public static double finalSecondPitch(int secondsLeft) {
		return Math.pow(2, (FINAL_SECONDS - secondsLeft) * SEMITONES_PER_SECOND / 12.0);
	}
}
