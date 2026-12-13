package se.metacraft.winter_dungeons.core.room;

/** The checkpoint rule (SPEC.md section 16): leaving a Room's course sends a Participant back and costs health. */
public final class Checkpoint {
	/** Half a heart: being sent back never takes the last of it. */
	private static final float LEFT = 1f;

	private Checkpoint() {
	}

	/** A Participant's health after being sent back. Never kills, never heals. */
	public static float healthAfter(float health, double damage) {
		return Math.max(Math.min(health, LEFT), (float) (health - damage));
	}
}
