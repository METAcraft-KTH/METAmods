package se.metacraft.winter_dungeons.mc.mixin;

import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The item setter is private; each bone of Krampus is an item display. */
@Mixin(Display.ItemDisplay.class)
public interface ItemDisplayAccessor {
	@Invoker("setItemStack")
	void dungeons$setItemStack(ItemStack stack);

	@Invoker("setItemTransform")
	void dungeons$setItemTransform(ItemDisplayContext context);
}
