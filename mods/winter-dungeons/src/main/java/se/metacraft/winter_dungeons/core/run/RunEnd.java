package se.metacraft.winter_dungeons.core.run;

/** A Run that just ended: send its Participants out, then the Dungeon is unlocked. */
public record RunEnd(Run run, EndCause cause, long elapsedTicks) {
}
