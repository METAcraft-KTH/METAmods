package se.metacraft.qol.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import se.metacraft.qol.void_anchor.VoidAnchorConfig;
import se.metacraft.qol.void_anchor.block.VoidAnchorBlock;
import se.metacraft.qol.void_anchor.block.VoidAnchorRefillBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(DispenserBlock.class)
public class DispenserBlockMixin {

	@ModifyExpressionValue(
			method = "dispenseFrom",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/block/DispenserBlock;getDispenseMethods(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;"
			)
	)
	private List<DispenseBehavior> metacraft_qol$refillVoidAnchor(
		List<DispenseBehavior> original, @Local(name = "source") BlockSource source,
		@Local(name = "itemStack") ItemStack stack
	) {
		var target = source.pos().relative(source.state().getValue(DispenserBlock.FACING));
		if (
				source.level().getBlockState(target).getBlock() instanceof VoidAnchorBlock
						&& VoidAnchorConfig.getInstance().enabled()
						&& VoidAnchorConfig.getInstance().isFuel(stack)
		) {
			return List.of(VoidAnchorRefillBehaviour.getInstance());
		}
		return original;
	}

}
