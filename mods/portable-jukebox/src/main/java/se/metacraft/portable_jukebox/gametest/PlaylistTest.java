package se.metacraft.portable_jukebox.gametest;

import net.fabricmc.fabric.api.gametest.v1.CustomTestMethodInvoker;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jspecify.annotations.NonNull;
import se.metacraft.lib.util.EntityRef;
import se.metacraft.portable_jukebox.item.BoomboxItems;
import se.metacraft.portable_jukebox.item.components.Autoplay;
import se.metacraft.portable_jukebox.item.components.BoomboxComponents;
import se.metacraft.portable_jukebox.item.components.BoomboxInvData;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

public class PlaylistTest implements CustomTestMethodInvoker {

	@GameTest
	public void fullBoomBoxFullCycle(GameTestHelper helper) {
		int size = 9;
		var storage = ItemContainerContents.fromItems(
			List.of(
				new ItemStack(Items.MUSIC_DISC_13),
				new ItemStack(Items.MUSIC_DISC_PIGSTEP),
				new ItemStack(Items.MUSIC_DISC_5),
				new ItemStack(Items.MUSIC_DISC_11),
				new ItemStack(Items.MUSIC_DISC_BLOCKS),
				new ItemStack(Items.MUSIC_DISC_BOUNCE),
				new ItemStack(Items.MUSIC_DISC_STAL),
				new ItemStack(Items.MUSIC_DISC_STRAD),
				new ItemStack(Items.MUSIC_DISC_FAR)
			)
		);
		var mainDisc = new BoomboxInvData(Optional.of(new ItemStackTemplate(Items.MUSIC_DISC_CHIRP)));
		var boombox = new ItemStack(
			BoomboxItems.BOOMBOX.builtInRegistryHolder(),
			1, DataComponentPatch.builder().set(
				BoomboxComponents.STORAGE_SIZE, size
			).set(
				BoomboxComponents.BOOMBOX_STORAGE, storage
			).set(
				BoomboxComponents.BOOMBOX, mainDisc
			).build()
		);
		var zombie = helper.spawnEntity(EntityTypes.ZOMBIE, helper.absolutePos(BlockPos.ZERO)).spawn();
		zombie.setItemInHand(InteractionHand.MAIN_HAND, boombox);
		for (int i = 0; i <= size; i++) {
			Autoplay.playFromStorage(
				boombox, EntityRef.fromEntity(zombie), zombie.getRandom()
			);
		}

		// With no free slot, the disc that was loaded takes the place of the one that replaces it, so the playlist rotates by one.
		var expectedStorage = ItemContainerContents.fromItems(
			List.of(
				new ItemStack(Items.MUSIC_DISC_FAR),
				new ItemStack(Items.MUSIC_DISC_13),
				new ItemStack(Items.MUSIC_DISC_PIGSTEP),
				new ItemStack(Items.MUSIC_DISC_5),
				new ItemStack(Items.MUSIC_DISC_11),
				new ItemStack(Items.MUSIC_DISC_BLOCKS),
				new ItemStack(Items.MUSIC_DISC_BOUNCE),
				new ItemStack(Items.MUSIC_DISC_STAL),
				new ItemStack(Items.MUSIC_DISC_STRAD)
			)
		);
		helper.assertTrue(
			mainDisc.equals(boombox.get(BoomboxComponents.BOOMBOX)),
			"Expected playing disc to be " + mainDisc + ", was " + boombox.get(BoomboxComponents.BOOMBOX)
		);
		helper.assertTrue(
			expectedStorage.equals(boombox.get(BoomboxComponents.BOOMBOX_STORAGE)),
			"Expected storage to be " + storage(expectedStorage) + ", was " + storage(boombox.get(BoomboxComponents.BOOMBOX_STORAGE))
		);
		helper.succeed();
	}

	@GameTest
	public void fullBoomBoxFullCycleMainMissing(GameTestHelper helper) {
		int size = 9;
		var storage = ItemContainerContents.fromItems(
			List.of(
				new ItemStack(Items.MUSIC_DISC_13),
				new ItemStack(Items.MUSIC_DISC_PIGSTEP),
				new ItemStack(Items.MUSIC_DISC_5),
				new ItemStack(Items.MUSIC_DISC_11),
				new ItemStack(Items.MUSIC_DISC_BLOCKS),
				new ItemStack(Items.MUSIC_DISC_BOUNCE),
				new ItemStack(Items.MUSIC_DISC_STAL),
				new ItemStack(Items.MUSIC_DISC_STRAD),
				new ItemStack(Items.MUSIC_DISC_FAR)
			)
		);

		var expectedStorage = ItemContainerContents.fromItems(
			List.of(
				new ItemStack(Items.MUSIC_DISC_13),
				new ItemStack(Items.MUSIC_DISC_PIGSTEP),
				new ItemStack(Items.MUSIC_DISC_5),
				new ItemStack(Items.MUSIC_DISC_11),
				new ItemStack(Items.MUSIC_DISC_BLOCKS),
				new ItemStack(Items.MUSIC_DISC_BOUNCE),
				new ItemStack(Items.MUSIC_DISC_STAL),
				new ItemStack(Items.MUSIC_DISC_STRAD)
			)
		);
		var boombox = new ItemStack(
			BoomboxItems.BOOMBOX.builtInRegistryHolder(),
			1, DataComponentPatch.builder().set(
				BoomboxComponents.STORAGE_SIZE, size
			).set(
				BoomboxComponents.BOOMBOX_STORAGE, storage
			).build()
		);
		var zombie = helper.spawnEntity(EntityTypes.ZOMBIE, helper.absolutePos(BlockPos.ZERO)).spawn();
		zombie.setItemInHand(InteractionHand.MAIN_HAND, boombox);
		for (int i = 0; i < size; i++) {
			Autoplay.playFromStorage(
				boombox, EntityRef.fromEntity(zombie), zombie.getRandom()
			);
		}

		helper.assertTrue(
			boombox.getOrDefault(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY).getItem().is(Items.MUSIC_DISC_FAR),
			"Expected playing disc to be " + Items.MUSIC_DISC_FAR + ", was " + boombox.get(BoomboxComponents.BOOMBOX)
		);
		helper.assertTrue(
			expectedStorage.equals(boombox.get(BoomboxComponents.BOOMBOX_STORAGE)),
			"Expected storage to be " + storage(expectedStorage) + ", was " + storage(boombox.get(BoomboxComponents.BOOMBOX_STORAGE))
		);
		helper.succeed();
	}

	@GameTest
	public void fullBoomBoxFullCycleFirstMissing(GameTestHelper helper) {
		int size = 9;
		var storage = ItemContainerContents.fromItems(
			List.of(
				ItemStack.EMPTY,
				new ItemStack(Items.MUSIC_DISC_PIGSTEP),
				new ItemStack(Items.MUSIC_DISC_5),
				new ItemStack(Items.MUSIC_DISC_11),
				new ItemStack(Items.MUSIC_DISC_BLOCKS),
				new ItemStack(Items.MUSIC_DISC_BOUNCE),
				new ItemStack(Items.MUSIC_DISC_STAL),
				new ItemStack(Items.MUSIC_DISC_STRAD),
				new ItemStack(Items.MUSIC_DISC_FAR)
			)
		);
		var mainDisc = new BoomboxInvData(Optional.of(new ItemStackTemplate(Items.MUSIC_DISC_CHIRP)));
		var boombox = new ItemStack(
			BoomboxItems.BOOMBOX.builtInRegistryHolder(),
			1, DataComponentPatch.builder().set(
				BoomboxComponents.STORAGE_SIZE, size
			).set(
				BoomboxComponents.BOOMBOX_STORAGE, storage
			).set(
				BoomboxComponents.BOOMBOX, mainDisc
			).build()
		);
		var zombie = helper.spawnEntity(EntityTypes.ZOMBIE, helper.absolutePos(BlockPos.ZERO)).spawn();
		zombie.setItemInHand(InteractionHand.MAIN_HAND, boombox);
		for (int i = 0; i < size; i++) {
			Autoplay.playFromStorage(
				boombox, EntityRef.fromEntity(zombie), zombie.getRandom()
			);
		}

		helper.assertTrue(
			mainDisc.equals(boombox.get(BoomboxComponents.BOOMBOX)),
			"Expected playing disc to be " + mainDisc + ", was " + boombox.get(BoomboxComponents.BOOMBOX)
		);
		helper.assertTrue(
			storage.equals(boombox.get(BoomboxComponents.BOOMBOX_STORAGE)),
			"Expected storage to be " + storage(storage) + ", was " + storage(boombox.get(BoomboxComponents.BOOMBOX_STORAGE))
		);
		helper.succeed();
	}

	@GameTest
	public void halfFullBoomboxFullCycle(GameTestHelper helper) {
		int size = 9;
		var storage = ItemContainerContents.fromItems(
			List.of(
				new ItemStack(Items.MUSIC_DISC_BOUNCE),
				new ItemStack(Items.MUSIC_DISC_STAL),
				new ItemStack(Items.MUSIC_DISC_STRAD),
				new ItemStack(Items.MUSIC_DISC_FAR)
			)
		);
		var mainDisc = new BoomboxInvData(Optional.of(new ItemStackTemplate(Items.MUSIC_DISC_CHIRP)));
		var boombox = new ItemStack(
			BoomboxItems.BOOMBOX.builtInRegistryHolder(),
			1, DataComponentPatch.builder().set(
			BoomboxComponents.STORAGE_SIZE, size
		).set(
			BoomboxComponents.BOOMBOX_STORAGE, storage
		).set(
			BoomboxComponents.BOOMBOX, mainDisc
		).build()
		);
		var zombie = helper.spawnEntity(EntityTypes.ZOMBIE, helper.absolutePos(BlockPos.ZERO)).spawn();
		zombie.setItemInHand(InteractionHand.MAIN_HAND, boombox);
		for (int i = 0; i < 5; i++) {
			Autoplay.playFromStorage(
				boombox, EntityRef.fromEntity(zombie), zombie.getRandom()
			);
		}

		helper.assertTrue(
			boombox.getOrDefault(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY).getItem().is(Items.MUSIC_DISC_CHIRP),
			"Expected playing disc to be " + Items.MUSIC_DISC_CHIRP + ", was " + boombox.get(BoomboxComponents.BOOMBOX)
		);
		helper.assertTrue(
			storage.equals(boombox.get(BoomboxComponents.BOOMBOX_STORAGE)),
			"Expected storage to be " + storage(storage) + ", was " + storage(boombox.get(BoomboxComponents.BOOMBOX_STORAGE))
		);
		helper.succeed();
	}

	@GameTest
	public void halfFullBoomboxFullCycleWithGap(GameTestHelper helper) {
		int size = 9;
		var storage = ItemContainerContents.fromItems(
			List.of(
				new ItemStack(Items.MUSIC_DISC_BOUNCE),
				new ItemStack(Items.MUSIC_DISC_STAL),
				ItemStack.EMPTY,
				ItemStack.EMPTY,
				new ItemStack(Items.MUSIC_DISC_STRAD),
				new ItemStack(Items.MUSIC_DISC_FAR)
			)
		);
		var expectedStorage = ItemContainerContents.fromItems(
			List.of(
				new ItemStack(Items.MUSIC_DISC_BOUNCE),
				new ItemStack(Items.MUSIC_DISC_STAL),
				new ItemStack(Items.MUSIC_DISC_CHIRP),
				ItemStack.EMPTY,
				ItemStack.EMPTY,
				new ItemStack(Items.MUSIC_DISC_FAR)
			)
		);
		var mainDisc = new BoomboxInvData(Optional.of(new ItemStackTemplate(Items.MUSIC_DISC_CHIRP)));
		var boombox = new ItemStack(
			BoomboxItems.BOOMBOX.builtInRegistryHolder(),
			1, DataComponentPatch.builder().set(
			BoomboxComponents.STORAGE_SIZE, size
		).set(
			BoomboxComponents.BOOMBOX_STORAGE, storage
		).set(
			BoomboxComponents.BOOMBOX, mainDisc
		).build()
		);
		var zombie = helper.spawnEntity(EntityTypes.ZOMBIE, helper.absolutePos(BlockPos.ZERO)).spawn();
		zombie.setItemInHand(InteractionHand.MAIN_HAND, boombox);
		for (int i = 0; i < 4 + 5; i++) {
			Autoplay.playFromStorage(
				boombox, EntityRef.fromEntity(zombie), zombie.getRandom()
			);
		}

		helper.assertTrue(
			boombox.getOrDefault(BoomboxComponents.BOOMBOX, BoomboxInvData.EMPTY).getItem().is(Items.MUSIC_DISC_STRAD),
			"Expected playing disc to be " + Items.MUSIC_DISC_STRAD + ", was " + boombox.get(BoomboxComponents.BOOMBOX)
		);
		helper.assertTrue(
			expectedStorage.equals(boombox.get(BoomboxComponents.BOOMBOX_STORAGE)),
			"Expected storage to be " + storage(expectedStorage) + ", was " + storage(boombox.get(BoomboxComponents.BOOMBOX_STORAGE))
		);
		helper.succeed();
	}

	@GameTest
	public void noOtherDiscs(GameTestHelper helper) {
		int size = 0;
		var mainDisc = new BoomboxInvData(Optional.of(new ItemStackTemplate(Items.MUSIC_DISC_CHIRP)));
		var boombox = new ItemStack(
			BoomboxItems.BOOMBOX.builtInRegistryHolder(),
			1, DataComponentPatch.builder().set(
				BoomboxComponents.STORAGE_SIZE, size
			).set(
				BoomboxComponents.BOOMBOX, mainDisc
			).build()
		);
		var zombie = helper.spawnEntity(EntityTypes.ZOMBIE, helper.absolutePos(BlockPos.ZERO)).spawn();
		zombie.setItemInHand(InteractionHand.MAIN_HAND, boombox);
		for (int i = 0; i < 5; i++) {
			Autoplay.playFromStorage(
				boombox, EntityRef.fromEntity(zombie), zombie.getRandom()
			);
		}

		helper.assertTrue(
			mainDisc.equals(boombox.get(BoomboxComponents.BOOMBOX)),
			"Expected playing disc to be " + mainDisc + ", was " + boombox.get(BoomboxComponents.BOOMBOX)
		);
		helper.assertFalse(
			boombox.has(BoomboxComponents.BOOMBOX_STORAGE),
			"Expected no storage, was " + storage(boombox.get(BoomboxComponents.BOOMBOX_STORAGE))
		);
		helper.succeed();
	}

	private static String storage(ItemContainerContents contents) {
		return contents != null ? contents.itemCopies().toList().toString() : "null";
	}

	@Override
	public void invokeTestMethod(
		@NonNull GameTestHelper helper,
		@NonNull Method method
	) throws ReflectiveOperationException {
		method.invoke(this, helper);
	}
}
