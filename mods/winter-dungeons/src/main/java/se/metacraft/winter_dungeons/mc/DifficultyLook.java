package se.metacraft.winter_dungeons.mc;

import se.metacraft.winter_dungeons.core.Difficulty;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * How a difficulty looks (SPEC.md sections 3 and 9): its text colour and its Difficulty Board wool. The one
 * place these are chosen, so text and wool always match.
 */
record DifficultyLook(ChatFormatting colour, Item wool) {
	static DifficultyLook of(Difficulty difficulty) {
		return switch (difficulty) {
			case EASY -> new DifficultyLook(ChatFormatting.GREEN, Items.WOOL.lime());
			case NORMAL -> new DifficultyLook(ChatFormatting.YELLOW, Items.WOOL.yellow());
			case HARD -> new DifficultyLook(ChatFormatting.RED, Items.WOOL.red());
		};
	}
}
