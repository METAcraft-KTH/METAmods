package se.metacraft.winter_dungeons.core.run;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Entity tags that mark Run mobs (SPEC.md sections 7 and 10). Every Run mob has {@link #MARK} and, while
 * its Run is active, the Run tag {@link #of(UUID)}. A mob whose Run tag names a Run that is no longer
 * active is left over: it loses persistence and its Run tag.
 */
public final class RunMobTag {
	/** On every Run mob, also after its Run (e.g. {@code /kill @e[tag=dungeons.run_mob]}). */
	public static final String MARK = "dungeons.run_mob";
	/** On the Boss, alongside the other tags (SPEC.md section 7). */
	public static final String BOSS = "dungeons.boss";
	/** On every Run entity (SPEC.md section 16), alongside the Run tag: never saved, gone when the Run ends. */
	public static final String ENTITY = "dungeons.run_entity";
	/** On Run mobs that vanish with their Run (the maze's), alongside the other tags; unlike Run entities they are saved. */
	public static final String VANISHES = "dungeons.vanishes";
	private static final String RUN_PREFIX = "dungeons.run.";

	private RunMobTag() {
	}

	public static String of(UUID runId) {
		return RUN_PREFIX + runId;
	}

	/** The Run named by a mob's Run tag. */
	public static Optional<UUID> runOf(Collection<String> tags) {
		for (String tag : tags) {
			if (tag.startsWith(RUN_PREFIX)) {
				try {
					return Optional.of(UUID.fromString(tag.substring(RUN_PREFIX.length())));
				} catch (IllegalArgumentException e) {
					// not ours
				}
			}
		}
		return Optional.empty();
	}

	/**
	 * Run mobs don't burn in daylight only while their Run is active (SPEC.md section 7). The Run tag is removed
	 * when the mob is released, so a mob still carrying one belongs to an active Run.
	 */
	public static boolean sunproof(Collection<String> tags) {
		return runOf(tags).isPresent();
	}

	public static boolean isRunEntity(Collection<String> tags) {
		return tags.contains(ENTITY);
	}

	/** The Run tag to remove if the mob belongs to a Run that is no longer active. */
	public static Optional<String> leftOver(Collection<String> tags, Predicate<UUID> isActive) {
		return runOf(tags).filter(run -> !isActive.test(run)).map(RunMobTag::of);
	}
}
