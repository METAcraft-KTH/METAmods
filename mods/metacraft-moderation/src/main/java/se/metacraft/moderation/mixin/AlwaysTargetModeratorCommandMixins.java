package se.metacraft.moderation.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.commands.*;
import se.metacraft.lib.commands.PlaySoundFromEntity;
import se.metacraft.moderation.EntitySelectorExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({PlaySoundFromEntity.class, BossBarCommands.class, StopSoundCommand.class, TellRawCommand.class, TitleCommand.class, ParticleCommand.class, PostEffectCommand.class})
public class AlwaysTargetModeratorCommandMixins {

	@ModifyExpressionValue(
			method = "register",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/commands/arguments/EntityArgument;players()Lnet/minecraft/commands/arguments/EntityArgument;"
			)
	)
	private static EntityArgument includeModerators(EntityArgument original) {
		((EntitySelectorExtension) original).metacraft$setAlwaysIncludeModerators(true);
		System.out.println("Test");
		return original;
	}

}
