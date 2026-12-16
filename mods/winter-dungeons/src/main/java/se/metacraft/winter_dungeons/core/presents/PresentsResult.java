package se.metacraft.winter_dungeons.core.presents;

import se.metacraft.winter_dungeons.core.run.EndCause;

/** The presents of a Run that is over. */
public record PresentsResult(PresentsTally tally, EndCause cause, long endedAtMillis) {

	/** {@code 5 of 16 turned in, 3 still carried (Hard, Victory)}. */
	public String describe() {
		String end = switch (cause) {
			case VICTORY -> "Victory";
			case TIME_UP -> "Time's up";
			case DEFEATED -> "Defeated";
			case CANCELLED -> "Cancelled";
		};
		return tally.turnedIn() + " of " + tally.offered() + " turned in, " + tally.carried() + " still carried ("
				+ tally.difficulty().displayName() + ", " + end + ")";
	}
}
