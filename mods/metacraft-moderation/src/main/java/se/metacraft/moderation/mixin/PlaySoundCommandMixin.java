package se.metacraft.moderation.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.brigadier.arguments.ArgumentType;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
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
					target = "Lnet/minecraft/commands/arguments/EntityArgument;players()Lcom/mojang/brigadier/arguments/ArgumentType;"
			)
	)
	private static ArgumentType<EntitySelector> includeModerators(ArgumentType<EntitySelector> original) {
		if (original instanceof SerializableArgument.ContextfulBrigadierWrapper<EntitySelector>(
			SerializableArgument<EntitySelector> argument
		)) {
			((EntitySelectorExtension) argument).metacraft$setAlwaysIncludeModerators(true);
		}
		return original;
	}

}
