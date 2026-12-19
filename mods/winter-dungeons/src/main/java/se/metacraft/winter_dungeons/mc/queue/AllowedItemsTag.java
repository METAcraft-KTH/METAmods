package se.metacraft.winter_dungeons.mc.queue;

import se.metacraft.winter_dungeons.core.queue.AllowedItems;
import se.metacraft.winter_dungeons.core.queue.AllowedPotions;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Translates between the {@code dungeons:allowed_items} item tag (SPEC.md section 6) and the core
 * {@link AllowedItems} rule. The tag is read fresh each time, so editing it in a data pack and running
 * {@code /reload} changes the rule without a rebuild.
 */
public final class AllowedItemsTag {
	static final TagKey<Item> TAG = TagKey.create(Registries.ITEM,
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "allowed_items"));

	private AllowedItemsTag() {
	}

	/** The rule as the currently loaded tag says. */
	static AllowedItems current() {
		Set<String> ids = new HashSet<>();
		for (Holder<Item> item : BuiltInRegistries.ITEM.getTagOrEmpty(TAG)) {
			ids.add(BuiltInRegistries.ITEM.getKey(item.value()).toString());
		}
		return new AllowedItems(ids);
	}

	/**
	 * The item id in every slot the rule checks: main inventory, hotbar, armour, offhand (all part of the
	 * {@link Inventory} container), plus the 2x2 crafting grid and the cursor, which would otherwise be a way to
	 * smuggle items past the check.
	 */
	static List<String> slots(ServerPlayer player) {
		List<ItemStack> stacks = new ArrayList<>();
		Inventory inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			stacks.add(inventory.getItem(i));
		}
		stacks.addAll(player.inventoryMenu.getCraftSlots().getItems());
		stacks.add(player.containerMenu.getCarried());
		return stacks.stream()
				.map(stack -> stack.isEmpty() || allowedPotion(stack) ? null : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())
				.toList();
	}

	/** A potion of {@link AllowedPotions}: it passes like an empty slot, whatever the tag says about potions. */
	private static boolean allowedPotion(ItemStack stack) {
		if (!AllowedPotions.ITEMS.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())) {
			return false;
		}
		PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
		if (potion == null) {
			return false;
		}
		List<String> effects = new ArrayList<>();
		potion.getAllEffects().forEach(effect -> effects.add(effect.getEffect().unwrapKey()
				.map(key -> key.identifier().toString()).orElse("")));
		return AllowedPotions.allows(effects);
	}

	/** The item's display name (translated on the player's client), e.g. {@code Ender Pearl}. */
	static Component name(String itemId) {
		return BuiltInRegistries.ITEM.getValue(Identifier.parse(itemId)).getDefaultInstance().getItemName();
	}

	/** Logs how many items the tag allows; warns if it's empty or missing (then every item is restricted). */
	public static void logSize() {
		int size = 0;
		for (Holder<Item> ignored : BuiltInRegistries.ITEM.getTagOrEmpty(TAG)) {
			size++;
		}
		if (size == 0) {
			DungeonsMod.LOGGER.warn("Item tag {} is empty or missing: every item is restricted", TAG.location());
		} else {
			DungeonsMod.LOGGER.info("Allowed Items ({}): {} items", TAG.location(), size);
		}
	}
}
