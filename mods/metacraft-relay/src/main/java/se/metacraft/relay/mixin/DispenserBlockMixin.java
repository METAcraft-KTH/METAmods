package se.metacraft.relay.mixin;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import se.metacraft.relay.blocks.block.RelayBlock;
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
	public List<DispenseBehavior> getBehaviorForItem(
		List<DispenseBehavior> fallback, @Local(name = "source") BlockSource pointer,
		@Local(name = "itemStack") ItemStack itemStack
	) {
		Direction direction = pointer.state().getValue(DispenserBlock.FACING);
		BlockPos targetPos = pointer.pos().relative(direction);
		if (RelayBlock.isChargeItem(itemStack, pointer.level(), targetPos)) {
			return ImmutableList.<DispenseBehavior>builder().add(RelayBlock.RefillBehaviour.getInstance()).addAll(fallback).build();
		}
		return fallback;
	}

}
