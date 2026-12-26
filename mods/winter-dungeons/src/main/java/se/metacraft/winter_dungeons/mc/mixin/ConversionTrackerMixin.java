package se.metacraft.winter_dungeons.mc.mixin;

import se.metacraft.winter_dungeons.core.run.RunMobTag;
import net.minecraft.world.entity.ConversionTracker;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Run mobs of an active Run don't convert over time (zombie/husk to drowned/zombie underwater, skeleton to
 * stray in powder snow). Converting would replace the mob with a new one, losing the Boss scaling (and the
 * Run's mob scaling), so the Run's Boss must never convert. Once the Run ends the Run tag is gone and vanilla
 * conversion is back.
 */
@Mixin(ConversionTracker.class)
public abstract class ConversionTrackerMixin {
	@Shadow
	@Final
	private Mob mob;

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void dungeons$runMobsDontConvert(CallbackInfo ci) {
		if (RunMobTag.runOf(mob.entityTags()).isPresent()) {
			ci.cancel();
		}
	}
}
