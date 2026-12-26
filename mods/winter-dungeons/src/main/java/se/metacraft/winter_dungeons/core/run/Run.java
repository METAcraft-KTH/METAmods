package se.metacraft.winter_dungeons.core.run;

import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.List;
import java.util.UUID;

/**
 * One group's attempt at a Dungeon (SPEC.md section 4). Immutable. The Start and Exit Point and the
 * time limit are copied from the setup at Run start, so setup changes only affect the next Run.
 *
 * @param startTick       server tick the Run started at (timer; not meaningful after a restart)
 * @param startedAtMillis wall-clock start time, for the saved record
 */
public record Run(UUID id, String dungeonName, Difficulty difficulty, List<UUID> participants,
		long startTick, long startedAtMillis, long timeLimitTicks, Point start, Point exit) {

	public Run {
		participants = List.copyOf(participants);
	}

	public long elapsedTicks(long nowTick) {
		return nowTick - startTick;
	}

	public long remainingTicks(long nowTick) {
		return Math.max(0, timeLimitTicks - elapsedTicks(nowTick));
	}

	public boolean isParticipant(UUID player) {
		return participants.contains(player);
	}
}
