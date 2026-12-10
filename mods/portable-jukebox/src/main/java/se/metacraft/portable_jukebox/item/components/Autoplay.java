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

	/**
	 * Move discs out of {@link #CURRENT_SLOT} into a free slot, 
	 * or return it if storage is full.
	 */
	@Deprecated(forRemoval = true) // Remove in season 7.
	@SuppressWarnings("removal")
	public static ItemStack migrateLegacy(ItemStack boombox) {
		var legacy = boombox.remove(BoomboxComponents.BOOMBOX);
		if (legacy == null || legacy.getItem().isEmpty()) return ItemStack.EMPTY;
		var disc = legacy.getItem();
		var storage = BoomboxItem.getStorageList(boombox);
		int slot = boombox.getOrDefault(BoomboxComponents.CURRENT_SLOT, -1);
		if (slot < 0 || slot >= storage.size() || !storage.get(slot).isEmpty()) {
			slot = freeSlot(storage);
		}
		if (slot < 0) return disc;
		storage.set(slot, disc);
		BoomboxItem.setStorage(boombox, ItemContainerContents.fromItems(storage));
		boombox.set(BoomboxComponents.CURRENT_SLOT, slot);
		return ItemStack.EMPTY;
	}

	/** The disc from before discs kept their slots that a boombox still holds, if it has not been migrated yet. */
	@Deprecated(forRemoval = true) // Remove in season 7.
	@SuppressWarnings("removal")
	public static ItemStack legacyDisc(ItemStack boombox) {
		var legacy = boombox.get(BoomboxComponents.BOOMBOX);
		return legacy == null ? ItemStack.EMPTY : legacy.getItem();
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
					if (!storage.get(i).isEmpty() && !(currentSlot.isPresent() && currentSlot.getAsInt() == i)) {
						filledSlots.add(i);
					}
				}
				// The playing disc is only picked again if it is the only one.
				if (filledSlots.isEmpty()) {
					return currentSlot.isPresent() && currentSlot.getAsInt() >= 0 && currentSlot.getAsInt() < storage.size() && !storage.get(currentSlot.getAsInt()).isEmpty()
						? currentSlot : OptionalInt.empty();
				}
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

	/** The first empty slot or -1 if they are all full. */
	private static int freeSlot(NonNullList<ItemStack> storage) {
		for (int i = 0; i < storage.size(); i++) {
			if (storage.get(i).isEmpty()) return i;
		}
		return -1;
	}

	private boolean pickNext(ItemStack boombox, RandomSource random) {
		var storage = BoomboxItem.getStorageList(boombox);
		var currentSlot = boombox.get(BoomboxComponents.CURRENT_SLOT);
		var slot = pickSlot(storage, currentSlot != null ? OptionalInt.of(currentSlot) : OptionalInt.empty(), random);
		if (slot.isEmpty()) return false;
		boombox.set(BoomboxComponents.CURRENT_SLOT, slot.getAsInt());
		return true;
	}
}
