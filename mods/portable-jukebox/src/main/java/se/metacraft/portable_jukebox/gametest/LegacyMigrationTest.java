package se.metacraft.portable_jukebox.gametest;

import com.mojang.serialization.JavaOps;
import net.fabricmc.fabric.api.gametest.v1.CustomTestMethodInvoker;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.NonNull;
import se.metacraft.portable_jukebox.block.BoomboxBlockEntity;
import se.metacraft.portable_jukebox.block.BoomboxBlocks;
import se.metacraft.portable_jukebox.item.BoomboxItem;
import se.metacraft.portable_jukebox.item.BoomboxItems;
import se.metacraft.portable_jukebox.item.components.Autoplay;
import se.metacraft.portable_jukebox.item.components.BoomboxComponents;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Boomboxes saved before discs kept their slots, written the way the old version saved them. */
@SuppressWarnings("removal")
public class LegacyMigrationTest implements CustomTestMethodInvoker {

	private static Map<String, Object> disc(String id) {
		return Map.of("id", id, "count", 1);
	}

	private static Object storage(Map<Integer, String> discs) {
		var list = new ArrayList<Object>();
		discs.forEach((slot, id) -> list.add(Map.of("slot", slot, "item", disc(id))));
		return list;
	}

	/** The old item as it is in the save file, before any datafixing. */
	private static Map<String, Object> oldBoombox(String legacyDisc, Integer storageSize, Map<Integer, String> stored, Integer currentSlot) {
		var components = new HashMap<String, Object>();
		if (legacyDisc != null) {
			components.put(key(BoomboxComponents.BOOMBOX), disc(legacyDisc));
		}
		if (storageSize != null) {
			components.put(key(BoomboxComponents.STORAGE_SIZE), storageSize);
		}
		if (!stored.isEmpty()) {
			components.put(key(BoomboxComponents.BOOMBOX_STORAGE), storage(stored));
		}
		if (currentSlot != null) {
			components.put(key(BoomboxComponents.CURRENT_SLOT), currentSlot);
		}
		return Map.of(
			"id", BuiltInRegistries.ITEM.getKey(BoomboxItems.BOOMBOX).toString(),
			"count", 1,
			"components", components
		);
	}

	private static String key(net.minecraft.core.component.DataComponentType<?> type) {
		return BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type).toString();
	}

	private static ItemStack load(GameTestHelper helper, Map<String, Object> saved) {
		var ops = helper.getLevel().registryAccess().createSerializationContext(JavaOps.INSTANCE);
		return ItemStack.CODEC.parse(ops, saved).getOrThrow(error -> new AssertionError("The old boombox no longer loads: " + error));
	}

	private static List<String> discs(ItemStack boombox) {
		var all = new ArrayList<ItemStack>(BoomboxItem.getStorageList(boombox));
		all.add(Autoplay.legacyDisc(boombox));
		return all.stream().filter(stack -> !stack.isEmpty()).map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()).sorted().toList();
	}

	@GameTest
	public void anOldBoomboxWithADiscLoadsAndKeepsItsSlot(GameTestHelper helper) {
		var boombox = load(helper, oldBoombox(
			"minecraft:music_disc_cat", 9, Map.of(0, "minecraft:music_disc_13", 4, "minecraft:music_disc_far"), 3
		));
		helper.assertTrue(
			discs(boombox).equals(List.of("minecraft:music_disc_13", "minecraft:music_disc_cat", "minecraft:music_disc_far")),
			"Expected every disc to load, got " + discs(boombox)
		);

		helper.assertTrue(Autoplay.migrateLegacy(boombox).isEmpty(), "Expected the loaded disc to fit");
		helper.assertTrue(boombox.get(BoomboxComponents.CURRENT_SLOT) == 3, "Expected the loaded disc in the slot it came from");
		helper.assertTrue(BoomboxItem.getDiscFromBoombox(boombox).orElseThrow().is(Items.MUSIC_DISC_CAT), "Expected the loaded disc to be the current one");
		helper.assertTrue(BoomboxItem.getComparatorOutput(boombox) == 2, "Expected the comparator to read the cat disc");

		// Saved again, then loaded again: nothing of the old format is left.
		var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var saved = ItemStack.CODEC.encodeStart(ops, boombox).getOrThrow();
		var reloaded = ItemStack.CODEC.parse(ops, saved).getOrThrow();
		helper.assertFalse(reloaded.has(BoomboxComponents.BOOMBOX), "Expected the old component to be gone once saved");
		helper.assertTrue(
			discs(reloaded).equals(List.of("minecraft:music_disc_13", "minecraft:music_disc_cat", "minecraft:music_disc_far")),
			"Expected every disc to survive saving, got " + discs(reloaded)
		);
		helper.succeed();
	}

	@GameTest
	public void anOldBoomboxWithAFullStorageReturnsItsDisc(GameTestHelper helper) {
		var boombox = load(helper, oldBoombox(
			"minecraft:music_disc_cat", 2, Map.of(0, "minecraft:music_disc_13", 1, "minecraft:music_disc_far"), 0
		));
		helper.assertTrue(Autoplay.migrateLegacy(boombox).is(Items.MUSIC_DISC_CAT), "Expected the disc back to drop, with no room for it");
		helper.assertTrue(
			discs(boombox).equals(List.of("minecraft:music_disc_13", "minecraft:music_disc_far")),
			"Expected only the stored discs to stay, got " + discs(boombox)
		);
		helper.succeed();
	}

	@GameTest
	public void anOldBoomboxWithAnEmptyLoadedDiscLoads(GameTestHelper helper) {
		// Every old boombox was given the component, empty when nothing was loaded.
		var saved = new HashMap<>(oldBoombox(null, 9, Map.of(1, "minecraft:music_disc_13"), null));
		@SuppressWarnings("unchecked")
		var components = new HashMap<>((Map<String, Object>) saved.get("components"));
		components.put(key(BoomboxComponents.BOOMBOX), Map.of());
		saved.put("components", components);
		var boombox = load(helper, saved);
		helper.assertTrue(Autoplay.migrateLegacy(boombox).isEmpty(), "Expected nothing to return");
		helper.assertFalse(boombox.has(BoomboxComponents.BOOMBOX), "Expected the empty old component to be removed");
		helper.assertTrue(discs(boombox).equals(List.of("minecraft:music_disc_13")), "Expected the one disc, got " + discs(boombox));
		helper.succeed();
	}

	@GameTest
	public void anOldBoomboxWithStorageSizeZeroStillLoads(GameTestHelper helper) {
		// Not handed out, but an item that can no longer be read is deleted, so it is worth knowing what happens.
		var boombox = load(helper, oldBoombox("minecraft:music_disc_far", 0, Map.of(), null));
		helper.assertTrue(BoomboxItem.storageSize(boombox) >= 1, "Expected at least the slot for the disc");
		helper.assertTrue(Autoplay.migrateLegacy(boombox).isEmpty(), "Expected the disc to fit");
		helper.succeed();
	}

	private BoomboxBlockEntity placed(GameTestHelper helper, ItemStack boombox) {
		var pos = BlockPos.ZERO;
		helper.setBlock(pos, BoomboxBlocks.BOOMBOX);
		var entity = (BoomboxBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
		entity.setBoombox(boombox);
		return entity;
	}

	@GameTest
	public void aPlacedOldBoomboxShowsItsDiscToHoppersAndComparators(GameTestHelper helper) {
		var boombox = load(helper, oldBoombox("minecraft:music_disc_cat", 9, Map.of(0, "minecraft:music_disc_13"), 3));
		var entity = placed(helper, boombox);

		helper.assertFalse(entity.getBoombox().has(BoomboxComponents.BOOMBOX), "Expected the old component to be migrated when placed");
		helper.assertTrue(entity.getItem(3).is(Items.MUSIC_DISC_CAT), "Expected the hopper to see the loaded disc in its slot");
		helper.assertTrue(entity.getItem(0).is(Items.MUSIC_DISC_13), "Expected the hopper to see the stored disc");
		helper.assertTrue(BoomboxItem.getComparatorOutput(entity.getBoombox()) == 2, "Expected the comparator to read the loaded disc");
		helper.succeed();
	}

	@GameTest
	public void aBoomboxLoadedFromTheWorldIsMigrated(GameTestHelper helper) {
		var boombox = load(helper, oldBoombox("minecraft:music_disc_cat", 9, Map.of(0, "minecraft:music_disc_13"), 3));
		var pos = BlockPos.ZERO;
		helper.setBlock(pos, BoomboxBlocks.BOOMBOX);
		var entity = (BoomboxBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));

		// A chunk loads the block entity from its tag, then gives it its level.
		var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var tag = new net.minecraft.nbt.CompoundTag();
		tag.putString("id", BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(BoomboxBlocks.BlockEntities.BOOMBOX).toString());
		tag.put("Jukebox", ItemStack.CODEC.encodeStart(ops, boombox).getOrThrow());
		var loaded = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(
			helper.absolutePos(pos), BoomboxBlocks.BOOMBOX.defaultBlockState(), tag, helper.getLevel().registryAccess()
		);
		helper.assertTrue(loaded instanceof BoomboxBlockEntity, "Expected a boombox block entity");
		var loadedBoombox = (BoomboxBlockEntity) loaded;
		helper.assertTrue(entity != null, "Expected the placed block entity");
		helper.getLevel().setBlockEntity(loadedBoombox);

		helper.runAfterDelay(5, () -> {
			helper.assertFalse(loadedBoombox.getBoombox().has(BoomboxComponents.BOOMBOX), "Expected the old component to be migrated once loaded");
			helper.assertTrue(loadedBoombox.getItem(3).is(Items.MUSIC_DISC_CAT), "Expected the loaded disc in its slot");
			helper.succeed();
		});
	}

	@Override
	public void invokeTestMethod(
		@NonNull GameTestHelper helper,
		@NonNull Method method
	) throws ReflectiveOperationException {
		method.invoke(this, helper);
	}
}
