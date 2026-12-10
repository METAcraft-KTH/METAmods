package se.metacraft.simplecustomfeatures.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import se.metacraft.simplecustomfeatures.objects.blocks.dynamic_portal.PortalBlockObject;

import java.util.List;

@Mixin(DispenserBlock.class)
public class DispenserBlockMixin {

	@ModifyReturnValue(method = "getDispenseMethods", at = @At("RETURN"))
	protected List<DispenseBehavior> getDispenserBehavior(
		List<DispenseBehavior> original,
		@Local(argsOnly = true, name = "level") ServerLevel world,
		@Local(argsOnly = true, name = "itemStack") ItemStack stack
	) {
		if (!(world instanceof ServerLevel sw)) return original;
		return PortalBlockObject.getForItem(stack, sw).map(portal -> portal.getDispenserBehaviour(original)).orElse(original);
	}

}
