package se.metacraft.moderation.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.commands.PlaySoundCommand;
import se.metacraft.moderation.EntitySelectorExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlaySoundCommand.class)
public class PlaySoundCommandMixin {

	@ModifyExpressionValue(
			method = "source",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/commands/arguments/EntityArgument;players()Lnet/minecraft/commands/arguments/EntityArgument;"
			)
	)
	private static EntityArgument includeModerators(EntityArgument original) {
		((EntitySelectorExtension) original).metacraft$setAlwaysIncludeModerators(true);
		System.out.println("Test123");
		return original;
	}

}
