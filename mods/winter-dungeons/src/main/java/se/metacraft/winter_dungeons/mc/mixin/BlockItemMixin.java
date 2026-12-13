package se.metacraft.winter_dungeons.mc.mixin;

import se.metacraft.winter_dungeons.mc.rails.Rails;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** {@code can_place_on} looks at the clicked block; rails must also end up on the track bed, not beside it. */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
	@Inject(method = "canPlace", at = @At("HEAD"), cancellable = true)
	private void dungeons$railsOnlyOnTrackBed(BlockPlaceContext context, BlockState state,
			CallbackInfoReturnable<Boolean> cir) {
		if (!Rails.mayPlace(context)) {
			cir.setReturnValue(false);
		}
	}
}
