package se.metacraft.winter_dungeons.mc.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;
import se.metacraft.winter_dungeons.core.item.ToolAbility;

import java.util.List;

/**
 * Its power: it mines instantly what Efficiency V and Haste II would, and deepslate. The speed is in the stack's own
 * {@code tool} component, so clients predict it and other tools aren't faster. Wherever the stack has been, it is put
 * right on the first tick in a player's inventory.
 */
final class SantasElfPickaxe extends AbilityTool {
	private static final TagKey<Block> INSTANT = TagKey.create(Registries.BLOCK, DungeonItems.id("santas_elf_pickaxe_instant"));

	/** What Efficiency V adds to the speed. */
	private static final float EFFICIENCY = 26;
	/** Netherite's 9 and Efficiency V, times Haste II's 1.4; the player adds Efficiency again. */
	private static final float HASTE_SPEED = (9 + EFFICIENCY) * 1.4f - EFFICIENCY;
	/** Instant is 30 times the hardness, and cobbled deepslate has 3.5. */
	private static final float DEEPSLATE_SPEED = 30 * 3.5f + 1 - EFFICIENCY;

	SantasElfPickaxe(Properties properties) {
		super(ToolAbility.PICKAXE, Items.NETHERITE_PICKAXE, properties);
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
		boolean active = owner instanceof ServerPlayer player && ToolAbilities.isActive(player, ToolAbility.PICKAXE);
		if (active != isFast(stack)) {
			stack.set(DataComponents.TOOL, active ? fast() : components().get(DataComponents.TOOL));
		}
	}

	private static boolean isFast(ItemStack stack) {
		return stack.getDestroySpeed(Blocks.DEEPSLATE.defaultBlockState()) >= DEEPSLATE_SPEED;
	}

	private static Tool fast() {
		return new Tool(List.of(
				Tool.Rule.deniesDrops(BuiltInRegistries.BLOCK.getOrThrow(ToolMaterial.NETHERITE.incorrectBlocksForDrops())),
				Tool.Rule.minesAndDrops(BuiltInRegistries.BLOCK.getOrThrow(INSTANT), DEEPSLATE_SPEED),
				Tool.Rule.minesAndDrops(BuiltInRegistries.BLOCK.getOrThrow(BlockTags.MINEABLE_WITH_PICKAXE), HASTE_SPEED)
		), 1, 1, true);
	}
}
