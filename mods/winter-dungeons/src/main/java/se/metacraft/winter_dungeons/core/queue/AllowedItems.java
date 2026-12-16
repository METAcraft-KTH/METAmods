package se.metacraft.winter_dungeons.core.queue;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The Allowed Items rule (SPEC.md section 6): given the item ids in the {@code dungeons:allowed_items} tag,
 * which of a player's items are restricted. Everything not in the tag is restricted.
 */
public final class AllowedItems {
	private static final String AIR = "minecraft:air";

	private final Set<String> allowed;

	/** @param allowed item ids in the tag, e.g. {@code minecraft:iron_sword} */
	public AllowedItems(Set<String> allowed) {
		this.allowed = Set.copyOf(allowed);
	}

	/**
	 * @param slots the item id in each slot (main inventory, hotbar, armour, offhand); {@code null}, {@code ""}
	 *              or {@code minecraft:air} for an empty slot
	 * @return each restricted item id once, in slot order
	 */
	public List<String> restricted(List<String> slots) {
		Set<String> restricted = new LinkedHashSet<>();
		for (String item : slots) {
			if (item != null && !item.isEmpty() && !item.equals(AIR) && !allowed.contains(item)) {
				restricted.add(item);
			}
		}
		return List.copyOf(restricted);
	}
}
