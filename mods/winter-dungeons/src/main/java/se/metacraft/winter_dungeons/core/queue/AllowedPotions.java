package se.metacraft.winter_dungeons.core.queue;

import java.util.Collection;
import java.util.Set;

/**
 * Potions that may come along although potions aren't Allowed Items (SPEC.md section 6; user, 2026-12-16): drinkable,
 * splash and lingering ones whose every effect is one of {@link #EFFECTS}, in any strength or length. A potion
 * without effects (water, awkward...) isn't one of them.
 */
public final class AllowedPotions {
	/** Item ids of the potions this rule looks at. */
	public static final Set<String> ITEMS = Set.of("minecraft:potion", "minecraft:splash_potion", "minecraft:lingering_potion");
	/** Effect ids: Swiftness, Strength, Invisibility, Healing and Regeneration. */
	public static final Set<String> EFFECTS = Set.of("minecraft:speed", "minecraft:strength", "minecraft:invisibility",
			"minecraft:instant_health", "minecraft:regeneration");

	private AllowedPotions() {
	}

	/** Whether a potion with these effect ids may come along. */
	public static boolean allows(Collection<String> effects) {
		return !effects.isEmpty() && EFFECTS.containsAll(effects);
	}
}
