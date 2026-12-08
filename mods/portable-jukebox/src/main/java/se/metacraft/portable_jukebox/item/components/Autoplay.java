package se.metacraft.portable_jukebox.item.components;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jspecify.annotations.NonNull;
import se.metacraft.lib.util.EntityRef;
import se.metacraft.portable_jukebox.item.BoomboxItem;

import java.util.Optional;
import java.util.OptionalInt;

public enum Autoplay implements StringRepresentable {
	FORWARDS("forwards"),
	RANDOM("random");

	public static final Codec<Autoplay> CODEC = StringRepresentable.fromEnum(Autoplay::values);

	private final String id;

	Autoplay(String id) {
		this.id = id;
	}

	@Override
	public @NonNull String getSerializedName() {
		return id;
	}

	public static void turnOff(ItemStack boombox) {
		boombox.remove(BoomboxComponents.AUTOPLAY);
	}

	public static Autoplay order(ItemStack boombox) {
		return boombox.has(BoomboxComponents.SHUFFLE) ? RANDOM : FORWARDS;
	}

	public static void togglePlaylist(ItemStack boombox) {
		if (boombox.has(BoomboxComponents.AUTOPLAY)) {
			turnOff(boombox);
		} else {
			boombox.set(BoomboxComponents.AUTOPLAY, Unit.INSTANCE);
		}
	}

	public static void toggleShuffle(ItemStack boombox) {
		if (boombox.has(BoomboxComponents.SHUFFLE)) {
			boombox.remove(BoomboxComponents.SHUFFLE);
		} else {
			boombox.set(BoomboxComponents.SHUFFLE, Unit.INSTANCE);
		}
	}

	public static boolean playFromStorage(ItemStack boombox, EntityRef playFrom, RandomSource random) {
		if (!order(boombox).pickNext(boombox, random)) return false;
		BoomboxItem.play(boombox, playFrom);
		return true;
	}

	/** Gives a loaded disc without a home slot one, if a slot is free. Returns whether anything changed. */
	public static boolean home(ItemStack boombox) {
		if (boombox.getOrDefault(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY).getItem().isEmpty() || homeSlot(boombox).isPresent()) {
			return false;
		}
		var storage = BoomboxItem.getStorageList(boombox);
		for (int i = 0; i < storage.size(); i++) {
			int slot = Math.floorMod(boombox.getOrDefault(BoomboxComponents.CURRENT_SLOT, -1) + 1 + i, storage.size());
			if (storage.get(slot).isEmpty()) {
				boombox.set(BoomboxComponents.CURRENT_SLOT, slot);
				return true;
			}
		}
		return false;
	}

	/** Plays the next disc if the playlist is on; false means stop as usual. */
	public static boolean playNext(ItemStack boombox, EntityRef playFrom, RandomSource random) {
		if (!boombox.has(BoomboxComponents.AUTOPLAY) || !order(boombox).pickNext(boombox, random)) return false;
		BoomboxItem.play(boombox, playFrom);
		return true;
	}

	public OptionalInt pickSlot(NonNullList<ItemStack> storage, OptionalInt currentSlot, RandomSource random) {
		switch (this) {
			case RANDOM -> {
				IntList filledSlots = new IntArrayList();
				for (int i = 0; i < storage.size(); i++) {
					if (!storage.get(i).isEmpty()) {
						filledSlots.add(i);
					}
				}
				if (filledSlots.isEmpty()) return OptionalInt.empty();
				return OptionalInt.of(filledSlots.getInt(random.nextInt(filledSlots.size())));
			}
			default -> {
				if (storage.stream().allMatch(ItemStack::isEmpty)) return OptionalInt.empty();
				for (int i = 0; i < storage.size(); i++) {
					int chosen = Math.floorMod(currentSlot.orElse(-1) + i + 1, storage.size());
					if (!storage.get(chosen).isEmpty()) {
						return OptionalInt.of(chosen);
					}
				}
				return currentSlot;
			}
		}
	}

	public Optional<Component> nextUp(ItemStack boombox, RandomSource random) {
		var stored = BoomboxItem.getStorageList(boombox);
		var currentSlot = boombox.get(BoomboxComponents.CURRENT_SLOT);
		var slot = pickSlot(stored, currentSlot != null ? OptionalInt.of(currentSlot) : OptionalInt.empty(), random);
		return slot.stream().mapToObj(stored::get).findAny()
			.map(next -> next.get(DataComponents.JUKEBOX_PLAYABLE))
			.map(disc -> Component.translatable(
				"portable_jukebox.gui.playlist.next_up", disc.song().value().description()
			).withStyle(ChatFormatting.AQUA));
	}

	/**
	 * The storage slot the loaded disc belongs in: the slot it was loaded from, as long as that is still empty.
	 * The menu shows the loaded disc there, glowing.
	 */
	public static OptionalInt homeSlot(ItemStack boombox) {
		var slot = boombox.get(BoomboxComponents.CURRENT_SLOT);
		if (slot == null || boombox.getOrDefault(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY).getItem().isEmpty()) {
			return OptionalInt.empty();
		}
		var storage = BoomboxItem.getStorageList(boombox);
		return slot >= 0 && slot < storage.size() && storage.get(slot).isEmpty() ? OptionalInt.of(slot) : OptionalInt.empty();
	}

	/**
	 * Loads the stored disc in the slot. The disc that was loaded goes back to its home slot, or if it has none
	 * (it was put in by hand) to the free slot nearest after the one just emptied. No other disc moves.
	 */
	public static void load(ItemStack boombox, int slot) {
		var storage = BoomboxItem.getStorageList(boombox);
		var current = boombox.getOrDefault(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY).getItem();
		var home = homeSlot(boombox);
		var next = storage.get(slot);
		storage.set(slot, ItemStack.EMPTY);
		if (!current.isEmpty()) {
			storage.set(home.isPresent() ? home.getAsInt() : freeSlotAfter(storage, slot), current.copy());
		}
		BoomboxItem.setStorage(boombox, ItemContainerContents.fromItems(storage));
		boombox.update(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY, inv -> inv.withItem(next));
		boombox.set(BoomboxComponents.CURRENT_SLOT, slot);
	}

	/** The first empty slot after the given one, wrapping around; the given slot itself, which must be empty, is the last resort. */
	private static int freeSlotAfter(NonNullList<ItemStack> storage, int slot) {
		for (int i = 1; i <= storage.size(); i++) {
			int candidate = (slot + i) % storage.size();
			if (storage.get(candidate).isEmpty()) return candidate;
		}
		return slot;
	}

	private boolean pickNext(ItemStack boombox, RandomSource random) {
		var storage = BoomboxItem.getStorageList(boombox);
		var currentSlot = boombox.get(BoomboxComponents.CURRENT_SLOT);
		var slot = pickSlot(storage, currentSlot != null ? OptionalInt.of(currentSlot) : OptionalInt.empty(), random);
		if (slot.isEmpty()) {
			return !boombox.getOrDefault(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY).getItem().isEmpty();
		}
		load(boombox, slot.getAsInt());
		return true;
	}
}
