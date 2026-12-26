package se.metacraft.winter_dungeons.core.run;

/** Why a Run ended (SPEC.md section 4, End). */
public enum EndCause {
	/** This Run's Boss died. */
	VICTORY,
	/** The timer reached 0. */
	TIME_UP,
	/** No living, online Participant left. */
	DEFEATED,
	/** Admin {@code stop}, or found still active at startup. */
	CANCELLED
}
