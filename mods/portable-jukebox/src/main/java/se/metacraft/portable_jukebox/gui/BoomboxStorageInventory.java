package se.metacraft.portable_jukebox.gui;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import se.metacraft.portable_jukebox.item.BoomboxItem;
import se.metacraft.portable_jukebox.item.components.BoomboxComponents;

/**
 * The stored discs. In the menu the disc in the current slot is shown glowing; the glow only ever exists
 * in what the menu sends, never in what is saved.
 */
public class BoomboxStorageInventory implements Container {

	private final ItemStack boombox;
	private final Runnable onUpdate;
	private final boolean glowCurrent;

	public BoomboxStorageInventory(ItemStack boombox, Runnable onUpdate, boolean glowCurrent) {
		this.boombox = boombox;
		this.onUpdate = onUpdate;
		this.glowCurrent = glowCurrent;
	}

	public static ItemStack glow(ItemStack disc) {
		var copy = disc.copy();
		copy.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		return copy;
	}

	public static ItemStack clean(ItemStack disc) {
		if (!Boolean.TRUE.equals(disc.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE))) return disc;
		var copy = disc.copy();
		copy.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
		return copy;
	}

	private boolean isCurrentSlot(int slot) {
		return glowCurrent && Integer.valueOf(slot).equals(boombox.get(BoomboxComponents.CURRENT_SLOT));
	}

	@Override
	public int getContainerSize() {
		return BoomboxItem.storageSize(boombox);
	}

	@Override
	public boolean isEmpty() {
		return BoomboxItem.reStream(BoomboxItem.getStorage(boombox)).findAny().isEmpty();
	}

	@Override
	public ItemStack getItem(int slot) {
		var items = BoomboxItem.getStorageList(boombox);
		if (slot >= items.size()) return ItemStack.EMPTY;
		var disc = items.get(slot);
		return isCurrentSlot(slot) && !disc.isEmpty() ? glow(disc) : disc;
	}

	@Override
	public ItemStack removeItem(int slot, int amount) {
		var items = BoomboxItem.getStorageList(boombox);
		if (slot >= items.size()) return ItemStack.EMPTY;
		var stack = items.get(slot).split(amount);
		BoomboxItem.setStorage(boombox, ItemContainerContents.fromItems(items));
		return stack;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		var items = BoomboxItem.getStorageList(boombox);
		if (slot >= items.size()) return ItemStack.EMPTY;
		var stack = items.set(slot, ItemStack.EMPTY);
		BoomboxItem.setStorage(boombox, ItemContainerContents.fromItems(items));
		return stack;
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		stack = clean(stack);
		var items = BoomboxItem.getStorageList(boombox);
		if (slot >= items.size()) return;
		items.set(slot, stack);
		BoomboxItem.setStorage(boombox, ItemContainerContents.fromItems(items));
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return stack.has(DataComponents.JUKEBOX_PLAYABLE);
	}

	@Override
	public void setChanged() {
		onUpdate.run();
	}

	@Override
	public boolean stillValid(Player player) {
		return true;
	}

	@Override
	public void clearContent() {
		boombox.remove(BoomboxComponents.BOOMBOX_STORAGE);
	}

	@Override
	public int getMaxStackSize() {
		return 1;
	}
}
