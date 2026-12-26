package se.metacraft.djul;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Simulates and performs atomic reward insertion into a player's main inventory. */
public final class InventoryHelper {

	private InventoryHelper() {}

	/**
	 * Returns {@code true} if every stack in {@code rewards} can fit completely inside the player's
	 * main 36 inventory slots without dropping anything.
	 */
	public static boolean canFitAll(Inventory inventory, List<ItemStack> rewards) {
		List<ItemStack> mainSlots = new ArrayList<>(Inventory.INVENTORY_SIZE);
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			mainSlots.add(inventory.getItem(i));
		}
		return canFitAll(mainSlots, inventory.getMaxStackSize(), rewards);
	}

	/** Pure slot-list overload for unit testing. */
	public static boolean canFitAll(List<ItemStack> mainSlots, int inventoryMaxStackSize, List<ItemStack> rewards) {
		List<ItemStack> simulated = new ArrayList<>(mainSlots.size());
		for (ItemStack slot : mainSlots) {
			simulated.add(slot.isEmpty() ? ItemStack.EMPTY : slot.copy());
		}

		for (ItemStack reward : rewards) {
			if (reward.isEmpty()) {
				continue;
			}
			int remaining = reward.getCount();
			int maxStack = Math.min(reward.getMaxStackSize(), inventoryMaxStackSize);

			// First pass: merge into existing partial stacks of the same item & components.
			for (int i = 0; i < simulated.size() && remaining > 0; i++) {
				ItemStack slot = simulated.get(i);
				if (!slot.isEmpty()
						&& slot.isStackable()
						&& slot.getCount() < maxStack
						&& ItemStack.isSameItemSameComponents(slot, reward)) {
					int canAdd = Math.min(remaining, maxStack - slot.getCount());
					slot.grow(canAdd);
					remaining -= canAdd;
				}
			}

			// Second pass: occupy empty slots.
			for (int i = 0; i < simulated.size() && remaining > 0; i++) {
				if (simulated.get(i).isEmpty()) {
					int toPlace = Math.min(remaining, maxStack);
					simulated.set(i, reward.copyWithCount(toPlace));
					remaining -= toPlace;
				}
			}

			if (remaining > 0) {
				return false;
			}
		}

		return true;
	}

	/** Adds all reward stacks to {@code player}'s inventory (should only be called after {@link #canFitAll}). */
	public static void giveAll(ServerPlayer player, List<ItemStack> rewards) {
		Inventory inventory = player.getInventory();
		for (ItemStack reward : rewards) {
			if (reward.isEmpty()) {
				continue;
			}
			ItemStack stack = reward.copy();
			if (!inventory.add(stack) && !stack.isEmpty()) {
				Djul.LOGGER.warn("Unexpected inventory overflow giving {} to {}; dropping remainder", stack, player.getName().getString());
				player.drop(stack, false, Prediction.SERVER_ONLY);
			}
		}
	}
}
