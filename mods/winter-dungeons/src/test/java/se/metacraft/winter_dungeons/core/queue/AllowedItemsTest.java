package se.metacraft.winter_dungeons.core.queue;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AllowedItemsTest {
	private final AllowedItems allowed = new AllowedItems(Set.of(
			"minecraft:iron_sword", "minecraft:bread", "minecraft:shield", "minecraft:diamond_helmet"));

	@Test
	void onlyAllowedItemsMeansNothingIsRestricted() {
		assertEquals(List.of(), allowed.restricted(List.of("minecraft:iron_sword", "minecraft:bread")));
	}

	@Test
	void emptySlotsAreFine() {
		assertEquals(List.of(), allowed.restricted(Arrays.asList(null, "", "minecraft:air", "minecraft:bread")));
	}

	@Test
	void listsEachRestrictedItemOnceInSlotOrder() {
		// Hotbar, main inventory, armour slots and offhand are all just slots to the rule.
		List<String> slots = List.of("minecraft:ender_pearl", "minecraft:bread", "minecraft:ender_pearl",
				"minecraft:diamond_helmet", "minecraft:elytra", "minecraft:shield");

		assertEquals(List.of("minecraft:ender_pearl", "minecraft:elytra"), allowed.restricted(slots));
	}

	@Test
	void anEmptyTagRestrictsEverything() {
		assertEquals(List.of("minecraft:bread"), new AllowedItems(Set.of()).restricted(List.of("minecraft:bread")));
	}
}
