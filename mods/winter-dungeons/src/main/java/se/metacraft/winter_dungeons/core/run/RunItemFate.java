package se.metacraft.winter_dungeons.core.run;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/** What happens to a Run item somebody holds (SPEC.md section 16). */
public enum RunItemFate {
	/** Its Run's living Participants may have it. */
	KEEP,
	/** The holder fell, left or never was a Participant: it appears at its Room's checkpoint. */
	RETURN,
	/** Its Run is over. */
	REMOVE;

	/** @param holdersRun the Run the holder is a living Participant of */
	public static RunItemFate of(UUID itemRun, Predicate<UUID> isActive, Optional<UUID> holdersRun) {
		return of(itemRun, isActive, false, false, holdersRun, holdersRun);
	}

	/**
	 * @param roomCleared   the item's Room is cleared: what is left of it is gone (user, 2026-12-12: the rails and the
	 *                      pickaxe once the village is done)
	 * @param tool          a Run tool (the rail pickaxe): any Participant of its Run keeps it, a fallen one too
	 * @param livingIn      the Run the holder is a living Participant of
	 * @param participantOf the Run the holder is a Participant of, living or fallen
	 */
	public static RunItemFate of(UUID itemRun, Predicate<UUID> isActive, boolean roomCleared, boolean tool,
			Optional<UUID> livingIn, Optional<UUID> participantOf) {
		if (!isActive.test(itemRun) || roomCleared) {
			return REMOVE;
		}
		Optional<UUID> keeper = tool ? participantOf : livingIn;
		return keeper.filter(itemRun::equals).isPresent() ? KEEP : RETURN;
	}
}
