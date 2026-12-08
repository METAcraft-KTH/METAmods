package se.metacraft.portable_jukebox.gui;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import se.metacraft.portable_jukebox.item.BoomboxItem;
import se.metacraft.portable_jukebox.item.components.Autoplay;
import se.metacraft.portable_jukebox.item.components.BoomboxComponents;
import se.metacraft.portable_jukebox.item.components.BoomboxInvData;

/**
 * The stored discs, with the loaded disc shown glowing in the slot it came from. Reads and writes there
 * go to the loaded disc, so the glow only ever exists in what the menu sends, never in what is saved.
 */
public class BoomboxStorageInventory implements Container {

	private final ItemStack boombox;
	private final Runnable onUpdate;

	public BoomboxStorageInventory(ItemStack boombox, Runnable onUpdate) {
		this.boombox = boombox;
		this.onUpdate = onUpdate;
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

	private boolean isLoadedSlot(int slot) {
		return Autoplay.homeSlot(boombox).orElse(-1) == slot;
	}

	private ItemStack loaded() {
		return boombox.getOrDefault(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY).getItem();
	}

	private void setLoaded(ItemStack disc) {
		boombox.update(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY, inv -> inv.withItem(disc));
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
		if (isLoadedSlot(slot)) return glow(loaded());
		var items = BoomboxItem.getStorageList(boombox);
		if (slot >= items.size()) return ItemStack.EMPTY;
		return items.get(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int amount) {
		if (isLoadedSlot(slot)) {
			var disc = loaded().split(amount);
			setLoaded(ItemStack.EMPTY);
			return disc;
		}
		var items = BoomboxItem.getStorageList(boombox);
		if (slot >= items.size()) return ItemStack.EMPTY;
		var stack = items.get(slot).split(amount);
		BoomboxItem.setStorage(boombox, ItemContainerContents.fromItems(items));
		return stack;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		if (isLoadedSlot(slot)) {
			var disc = loaded();
			setLoaded(ItemStack.EMPTY);
			return disc;
		}
		var items = BoomboxItem.getStorageList(boombox);
		if (slot >= items.size()) return ItemStack.EMPTY;
		var stack = items.set(slot, ItemStack.EMPTY);
		BoomboxItem.setStorage(boombox, ItemContainerContents.fromItems(items));
		return stack;
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		stack = clean(stack);
		if (isLoadedSlot(slot)) {
			setLoaded(stack);
			return;
		}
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
