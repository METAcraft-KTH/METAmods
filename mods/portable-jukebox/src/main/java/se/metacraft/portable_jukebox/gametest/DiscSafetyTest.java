package se.metacraft.portable_jukebox.gametest;

import net.fabricmc.fabric.api.gametest.v1.CustomTestMethodInvoker;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jspecify.annotations.NonNull;
import se.metacraft.portable_jukebox.gui.BoomboxInventory;
import se.metacraft.portable_jukebox.gui.BoomboxStorageInventory;
import se.metacraft.portable_jukebox.item.BoomboxItem;
import se.metacraft.portable_jukebox.item.BoomboxItems;
import se.metacraft.portable_jukebox.item.components.Autoplay;
import se.metacraft.portable_jukebox.item.components.BoomboxComponents;
import se.metacraft.portable_jukebox.item.components.BoomboxEntityEntry;
import se.metacraft.portable_jukebox.item.components.BoomboxInvData;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

/** A disc must never be lost or duplicated, whatever state a boombox is in or has been left in by an older version. */
public class DiscSafetyTest implements CustomTestMethodInvoker {

	private static final Item[] DISCS = {
		Items.MUSIC_DISC_13, Items.MUSIC_DISC_CAT, Items.MUSIC_DISC_BLOCKS, Items.MUSIC_DISC_CHIRP, Items.MUSIC_DISC_FAR,
		Items.MUSIC_DISC_STAL, Items.MUSIC_DISC_STRAD, Items.MUSIC_DISC_PIGSTEP, Items.MUSIC_DISC_5, Items.MUSIC_DISC_11
	};

	private static ItemStack boombox(int size, List<ItemStack> storage, ItemStack loaded, Integer currentSlot) {
		var components = DataComponentPatch.builder().set(BoomboxComponents.STORAGE_SIZE, size);
		if (storage.stream().anyMatch(stack -> !stack.isEmpty())) {
			components.set(BoomboxComponents.BOOMBOX_STORAGE, ItemContainerContents.fromItems(storage));
		}
		if (!loaded.isEmpty()) {
			components.set(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY.withItem(loaded));
		}
		if (currentSlot != null) {
			components.set(BoomboxComponents.CURRENT_SLOT, currentSlot);
		}
		return new ItemStack(BoomboxItems.BOOMBOX.builtInRegistryHolder(), 1, components.build());
	}

	/** The loaded disc and every stored one, as sorted item ids. */
	private static List<String> discs(ItemStack boombox) {
		var all = new ArrayList<ItemStack>(BoomboxItem.getStorageList(boombox));
		all.add(boombox.getOrDefault(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY).getItem());
		return all.stream().filter(stack -> !stack.isEmpty()).map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()).sorted().toList();
	}

	private static boolean glows(ItemStack stack) {
		return stack.has(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
	}

	private static boolean anyGlow(ItemStack boombox) {
		return glows(boombox.getOrDefault(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY).getItem())
				|| BoomboxItem.getStorageList(boombox).stream().anyMatch(DiscSafetyTest::glows);
	}

	@GameTest
	public void randomOperationsNeverLoseOrDuplicateDiscs(GameTestHelper helper) {
		var random = RandomSource.create(20261208L);
		for (int round = 0; round < 300; round++) {
			int size = 1 + random.nextInt(18);
			var storage = NonNullList.withSize(size, ItemStack.EMPTY);
			for (int i = 0; i < size; i++) {
				if (random.nextInt(10) < 6) storage.set(i, new ItemStack(DISCS[random.nextInt(DISCS.length)]));
			}
			var loaded = random.nextInt(10) < 7 ? new ItemStack(DISCS[random.nextInt(DISCS.length)]) : ItemStack.EMPTY;
			// Includes slots that are occupied, and ones that are out of range, as old data can have.
			Integer currentSlot = random.nextInt(10) < 4 ? null : random.nextInt(size + 6) - 3;
			var boombox = boombox(size, storage, loaded, currentSlot);
			var before = discs(boombox);
			var storageInventory = new BoomboxStorageInventory(boombox, () -> { });
			var loadedInventory = new BoomboxInventory(boombox, () -> { });

			var held = new ArrayList<ItemStack>();

			for (int step = 0; step < 40; step++) {
				String operation;
				switch (random.nextInt(6)) {
					case 0 -> {
						operation = "next in order";
						var slot = Autoplay.FORWARDS.pickSlot(BoomboxItem.getStorageList(boombox), currentSlotOf(boombox), random);
						if (slot.isPresent()) Autoplay.load(boombox, slot.getAsInt());
					}
					case 1 -> {
						operation = "random order";
						var slot = Autoplay.RANDOM.pickSlot(BoomboxItem.getStorageList(boombox), currentSlotOf(boombox), random);
						if (slot.isPresent()) Autoplay.load(boombox, slot.getAsInt());
					}
					case 2 -> {
						operation = "home";
						Autoplay.home(boombox);
					}
					case 3 -> {
						// A click on a slot: pick up what is there, then put it back, which swaps it with whatever the slot shows by then.
						operation = "pick up from a storage slot and put it back";
						int slot = random.nextInt(size);
						var picked = storageInventory.removeItem(slot, 1);
						helper.assertFalse(glows(picked), "Round " + round + ": a disc picked up from the menu has the menu's glow");
						var shown = storageInventory.getItem(slot);
						storageInventory.setItem(slot, picked);
						if (!shown.isEmpty()) held.add(BoomboxStorageInventory.clean(shown));
					}
					case 4 -> {
						operation = "put a held disc in a free slot";
						for (int slot = 0; slot < size && !held.isEmpty(); slot++) {
							if (storageInventory.getItem(slot).isEmpty()) {
								storageInventory.setItem(slot, held.removeLast());
							}
						}
					}
					default -> {
						operation = "take and return the loaded disc";
						var taken = loadedInventory.removeItemNoUpdate(0);
						loadedInventory.setItem(0, taken.isEmpty() ? taken : BoomboxStorageInventory.glow(taken));
					}
				}
				var all = new ArrayList<>(discs(boombox));
				held.forEach(stack -> all.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
				all.sort(null);
				helper.assertTrue(
					before.equals(all),
					"Round " + round + " step " + step + " (" + operation + "): the discs were " + before + " and are now " + all
				);
				helper.assertFalse(anyGlow(boombox), "Round " + round + " step " + step + " (" + operation + "): the menu's glow was saved in the boombox");
				var home = Autoplay.homeSlot(boombox);
				helper.assertTrue(
					home.isEmpty() || BoomboxItem.getStorageList(boombox).get(home.getAsInt()).isEmpty(),
					"Round " + round + " step " + step + " (" + operation + "): the home slot " + home + " holds a disc"
				);
			}
		}
		helper.succeed();
	}

	private static OptionalInt currentSlotOf(ItemStack boombox) {
		var slot = boombox.get(BoomboxComponents.CURRENT_SLOT);
		return slot != null ? OptionalInt.of(slot) : OptionalInt.empty();
	}

	@GameTest
	public void menuSlotOfTheLoadedDiscRoundTrips(GameTestHelper helper) {
		var boombox = boombox(9, NonNullList.withSize(9, ItemStack.EMPTY), new ItemStack(Items.MUSIC_DISC_CAT), 3);
		var inventory = new BoomboxStorageInventory(boombox, () -> { });
		helper.assertTrue(Autoplay.homeSlot(boombox).equals(OptionalInt.of(3)), "Expected the loaded disc to show in slot 3");
		helper.assertTrue(glows(inventory.getItem(3)) && inventory.getItem(3).is(Items.MUSIC_DISC_CAT), "Expected a glowing cat disc in slot 3");
		helper.assertFalse(anyGlow(boombox), "The glow must only be in what the menu shows");

		var taken = inventory.removeItem(3, 1);
		helper.assertTrue(taken.is(Items.MUSIC_DISC_CAT) && !glows(taken), "Expected the cat disc, without the glow");
		helper.assertTrue(discs(boombox).isEmpty(), "Expected the boombox to be empty after taking its disc");

		inventory.setItem(3, BoomboxStorageInventory.glow(taken));
		helper.assertTrue(discs(boombox).equals(List.of("minecraft:music_disc_cat")), "Expected the disc back, once: " + discs(boombox));
		helper.assertFalse(anyGlow(boombox), "The glow must not be saved when a disc is put back");
		helper.succeed();
	}

	@GameTest
	public void anOldBoomboxWithoutStorageKeepsItsDisc(GameTestHelper helper) {
		var boombox = new ItemStack(BoomboxItems.BOOMBOX.builtInRegistryHolder(), 1, DataComponentPatch.builder()
				.set(BoomboxComponents.STORAGE_SIZE, 0)
				.set(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY.withItem(new ItemStack(Items.MUSIC_DISC_FAR))).build());
		helper.assertTrue(BoomboxItem.storageSize(boombox) == 1, "Expected the slot of the loaded disc even without the storage upgrade");
		helper.assertTrue(Autoplay.home(boombox), "Expected the loaded disc to be given a home");
		helper.assertTrue(discs(boombox).equals(List.of("minecraft:music_disc_far")), "Expected the one disc, got " + discs(boombox));
		helper.assertFalse(boombox.has(BoomboxComponents.BOOMBOX_STORAGE), "Giving the disc a home must not store a copy of it");
		helper.succeed();
	}

	@GameTest
	public void aSoundSourceThatNoLongerExistsIsForgotten(GameTestHelper helper) {
		var source = UUID.randomUUID();
		var boombox = new ItemStack(BoomboxItems.BOOMBOX.builtInRegistryHolder(), 1, DataComponentPatch.builder()
				.set(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY.withItem(new ItemStack(Items.MUSIC_DISC_CAT)))
				.set(BoomboxComponents.BOOMBOX_ENTITY, new BoomboxEntityEntry(source)).build());

		helper.assertFalse(BoomboxItem.clearStale(boombox, id -> id.equals(source)), "A sound source that exists must not be forgotten");
		helper.assertTrue(boombox.has(BoomboxComponents.BOOMBOX_ENTITY), "Expected the boombox to keep the sound source that exists");

		helper.assertTrue(BoomboxItem.clearStale(boombox, id -> false), "Expected the missing sound source to be forgotten");
		helper.assertFalse(boombox.has(BoomboxComponents.BOOMBOX_ENTITY), "Expected no sound source to be left");
		helper.assertTrue(discs(boombox).equals(List.of("minecraft:music_disc_cat")), "Forgetting the sound source must keep the disc");
		helper.assertFalse(BoomboxItem.clearStale(boombox, id -> false), "Expected nothing to forget the second time");
		helper.succeed();
	}

	@Override
	public void invokeTestMethod(
		@NonNull GameTestHelper helper,
		@NonNull Method method
	) throws ReflectiveOperationException {
		method.invoke(this, helper);
	}
}
