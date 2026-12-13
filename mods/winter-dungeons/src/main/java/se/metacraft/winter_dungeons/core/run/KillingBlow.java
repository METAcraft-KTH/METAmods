package se.metacraft.winter_dungeons.core.run;

/** What a killing blow on a player does (SPEC.md section 4, Falling: there is no real death in a Run). */
public enum KillingBlow {
	/** Not in an active Run: vanilla death. */
	DIE,
	/** A living Participant: the death is cancelled and they fall (become a spectator, keep everything). */
	FALL,
	/** A fallen Participant (e.g. {@code /kill} on a spectator): cancelled, nothing changes. */
	ALREADY_FALLEN;

	/**
	 * @param saved     the player's Run data, or {@code null}
	 * @param runActive whether the Run in {@code saved} is still active
	 */
	public static KillingBlow of(ParticipantState saved, boolean runActive) {
		if (saved == null || !runActive) {
			return DIE;
		}
		return saved.fallen() ? ALREADY_FALLEN : FALL;
	}
}
