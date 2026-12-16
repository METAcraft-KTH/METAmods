package se.metacraft.winter_dungeons.core.queue;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Potions that may come along (SPEC.md section 6; user, 2026-12-16). */
class AllowedPotionsTest {
	@Test
	void theFiveEffectsAreAllowed() {
		for (String effect : List.of("minecraft:speed", "minecraft:strength", "minecraft:invisibility",
				"minecraft:instant_health", "minecraft:regeneration")) {
			assertTrue(AllowedPotions.allows(List.of(effect)), effect);
		}
	}

	@Test
	void othersAreNot() {
		assertFalse(AllowedPotions.allows(List.of("minecraft:fire_resistance")));
		assertFalse(AllowedPotions.allows(List.of("minecraft:slow_falling")));
		assertFalse(AllowedPotions.allows(List.of("minecraft:instant_damage")));
	}

	@Test
	void everyEffectMustBeAllowed() {
		assertTrue(AllowedPotions.allows(List.of("minecraft:speed", "minecraft:strength")));
		assertFalse(AllowedPotions.allows(List.of("minecraft:speed", "minecraft:jump_boost")));
	}

	@Test
	void aPotionWithoutEffectsIsNot() {
		assertFalse(AllowedPotions.allows(List.of()));
	}
}
