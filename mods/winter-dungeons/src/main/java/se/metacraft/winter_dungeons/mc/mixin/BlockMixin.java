package se.metacraft.winter_dungeons.mc.mixin;

import se.metacraft.winter_dungeons.mc.rails.Rails;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A Run's rails never become ordinary rails. */
@Mixin(Block.class)
public abstract class BlockMixin {
	@Inject(method = "popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
			+ "Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"), cancellable = true)
	private static void dungeons$railsDontDrop(Level level, BlockPos pos, ItemStack stack, CallbackInfo ci) {
		if (Rails.catchDrop(level, pos, stack)) {
			ci.cancel();
		}
	}
}
