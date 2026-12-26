package se.metacraft.portable_jukebox.gametest;

import net.fabricmc.fabric.api.gametest.v1.CustomTestMethodInvoker;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jspecify.annotations.NonNull;
import se.metacraft.portable_jukebox.item.BoomboxItem;
import se.metacraft.portable_jukebox.item.BoomboxItems;
import se.metacraft.portable_jukebox.item.components.BoomboxComponents;
import se.metacraft.portable_jukebox.item.components.BoomboxEntityEntry;

import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;

public class StaleSoundSourceTest implements CustomTestMethodInvoker {

	private static ItemStack boomboxPlayingFrom(UUID source) {
		var boombox = new ItemStack(BuiltInRegistries.ITEM.wrapAsHolder(BoomboxItems.BOOMBOX));
		boombox.set(BoomboxComponents.BOOMBOX_STORAGE, ItemContainerContents.fromItems(List.of(new ItemStack(Items.MUSIC_DISC_CAT))));
		boombox.set(BoomboxComponents.CURRENT_SLOT, 0);
		boombox.set(BoomboxComponents.BOOMBOX_ENTITY, new BoomboxEntityEntry(source));
		return boombox;
	}

	@GameTest
	public void aSoundSourceThatNoLongerExistsIsForgotten(GameTestHelper helper) {
		var source = UUID.randomUUID();
		var boombox = boomboxPlayingFrom(source);

		helper.assertFalse(BoomboxItem.clearStale(boombox, id -> id.equals(source)), "A sound source that exists must not be forgotten");
		helper.assertTrue(boombox.has(BoomboxComponents.BOOMBOX_ENTITY), "Expected the boombox to keep the sound source that exists");

		helper.assertTrue(BoomboxItem.clearStale(boombox, id -> false), "Expected the missing sound source to be forgotten");
		helper.assertFalse(boombox.has(BoomboxComponents.BOOMBOX_ENTITY), "Expected no sound source to be left");
		helper.assertTrue(BoomboxItem.getDiscFromBoombox(boombox).isPresent(), "Forgetting the sound source must keep the disc");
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
