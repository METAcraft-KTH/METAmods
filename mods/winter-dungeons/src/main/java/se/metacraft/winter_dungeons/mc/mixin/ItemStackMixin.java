package se.metacraft.winter_dungeons.mc.mixin;

import se.metacraft.winter_dungeons.mc.run.Durability;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No durability damage for Participants. Every way an item wears out asks this method how much; 0 = not at all. */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
	@Inject(method = "processDurabilityChange", at = @At("HEAD"), cancellable = true)
	private void dungeons$keepDurability(int amount, ServerLevel level, ServerPlayer player,
			CallbackInfoReturnable<Integer> cir) {
		if (Durability.kept(player)) {
			cir.setReturnValue(0);
		}
	}
}
