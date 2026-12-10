package se.metacraft.qol.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;
import se.metacraft.qol.dispenser_horn.DispenserHorn;

@Mixin(Items.class)
public class ItemsMixin {

	@ModifyExpressionValue(
		method = "<clinit>",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/item/Item$Properties;delayedComponent(Lnet/minecraft/core/component/DataComponentType;Lnet/minecraft/core/component/DataComponentInitializers$SingleComponentInitializer;)Lnet/minecraft/world/item/Item$Properties;",
			ordinal = 0
		),
		slice = @Slice(
			from = @At(
				value = "FIELD",
				target = "Lnet/minecraft/core/component/DataComponents;INSTRUMENT:Lnet/minecraft/core/component/DataComponentType;",
				opcode = Opcodes.GETSTATIC
			)
		)
	)
	private static Item.Properties test(Item.Properties original) {
		return original.dispensed(DispenserHorn.GOAT_HORN_KEY);
	}

}
