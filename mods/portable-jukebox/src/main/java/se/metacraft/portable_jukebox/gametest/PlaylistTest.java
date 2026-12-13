package se.metacraft.portable_jukebox.gametest;

import net.fabricmc.fabric.api.gametest.v1.CustomTestMethodInvoker;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jspecify.annotations.NonNull;
import se.metacraft.lib.util.EntityRef;
import se.metacraft.portable_jukebox.item.BoomboxItem;
import se.metacraft.portable_jukebox.item.BoomboxItems;
import se.metacraft.portable_jukebox.item.components.Autoplay;
import se.metacraft.portable_jukebox.item.components.BoomboxComponents;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** What the skip button and the playlist play, in order. */
public class PlaylistTest implements CustomTestMethodInvoker {

	private static final Item[] ALL = {
		Items.MUSIC_DISC_13, Items.MUSIC_DISC_PIGSTEP, Items.MUSIC_DISC_5, Items.MUSIC_DISC_11, Items.MUSIC_DISC_BLOCKS
	};

	/** A boombox with the discs in the given slots (null for an empty slot), as if the player had put them there. */
	private static ItemStack boombox(int size, Item... slots) {
		var discs = new ArrayList<ItemStack>();
		for (var slot : slots) {
			discs.add(slot == null ? ItemStack.EMPTY : new ItemStack(slot));
		}
		return new ItemStack(BuiltInRegistries.ITEM.wrapAsHolder(BoomboxItems.BOOMBOX), 1, DataComponentPatch.builder()
			.set(BoomboxComponents.STORAGE_SIZE, size)
			.set(BoomboxComponents.BOOMBOX_STORAGE, ItemContainerContents.fromItems(discs))
			.build());
	}

	/** The discs that play, one per press of skip. */
	private static List<Item> skip(GameTestHelper helper, ItemStack boombox, int times) {
		var zombie = helper.spawnEntity(EntityTypes.ZOMBIE, helper.absolutePos(BlockPos.ZERO)).spawn();
		zombie.setItemInHand(InteractionHand.MAIN_HAND, boombox);
		var played = new ArrayList<Item>();
		for (int i = 0; i < times; i++) {
			Autoplay.playFromStorage(boombox, EntityRef.fromEntity(zombie), zombie.getRandom());
			played.add(BoomboxItem.getDiscFromBoombox(boombox).map(ItemStack::getItem).orElse(Items.AIR));
		}
		return played;
	}

	@GameTest
	public void playsEveryDiscOnceThenStartsOver(GameTestHelper helper) {
		var boombox = boombox(9, ALL);
		var played = skip(helper, boombox, ALL.length * 2);

		var expected = new ArrayList<Item>();
		for (int lap = 0; lap < 2; lap++) {
			expected.addAll(List.of(ALL));
		}
		helper.assertTrue(played.equals(expected), "Expected two laps in order, played " + played);
		helper.succeed();
	}

	@GameTest
	public void skipsOverEmptySlots(GameTestHelper helper) {
		var boombox = boombox(9, Items.MUSIC_DISC_BOUNCE, Items.MUSIC_DISC_STAL, null, null, Items.MUSIC_DISC_STRAD);
		var played = skip(helper, boombox, 4);

		helper.assertTrue(
			played.equals(List.of(Items.MUSIC_DISC_BOUNCE, Items.MUSIC_DISC_STAL, Items.MUSIC_DISC_STRAD, Items.MUSIC_DISC_BOUNCE)),
			"Expected the empty slots to be skipped, played " + played
		);
		helper.succeed();
	}

	@GameTest
	public void aLoneDiscPlaysAgain(GameTestHelper helper) {
		var boombox = boombox(9, null, null, Items.MUSIC_DISC_CHIRP);
		var played = skip(helper, boombox, 3);

		helper.assertTrue(played.equals(List.of(Items.MUSIC_DISC_CHIRP, Items.MUSIC_DISC_CHIRP, Items.MUSIC_DISC_CHIRP)), "Expected the one disc each time, played " + played);
		helper.succeed();
	}

	@GameTest
	public void skippingChangesNothingButWhatPlays(GameTestHelper helper) {
		var boombox = boombox(9, ALL);
		var before = boombox.get(BoomboxComponents.BOOMBOX_STORAGE);
		skip(helper, boombox, 7);

		helper.assertTrue(before.equals(boombox.get(BoomboxComponents.BOOMBOX_STORAGE)), "Expected every disc to stay in its slot");
		helper.succeed();
	}

	@GameTest
	public void shuffleNeverRepeatsADiscUnlessItIsTheOnlyOne(GameTestHelper helper) {
		var boombox = boombox(9, Items.MUSIC_DISC_13, null, Items.MUSIC_DISC_CAT, Items.MUSIC_DISC_FAR);
		boombox.set(BoomboxComponents.SHUFFLE, net.minecraft.util.Unit.INSTANCE);
		var played = skip(helper, boombox, 60);

		for (int i = 1; i < played.size(); i++) {
			helper.assertFalse(played.get(i) == played.get(i - 1), "Expected a different disc than " + played.get(i - 1) + " after it, played " + played);
		}
		helper.succeed();
	}

	@GameTest
	public void noDiscsPlaysNothing(GameTestHelper helper) {
		var boombox = new ItemStack(BuiltInRegistries.ITEM.wrapAsHolder(BoomboxItems.BOOMBOX));
		var played = skip(helper, boombox, 3);

		helper.assertTrue(played.equals(List.of(Items.AIR, Items.AIR, Items.AIR)), "Expected nothing to play, played " + played);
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
