package se.metacraft.winter_dungeons.mc.mixin;

import se.metacraft.winter_dungeons.core.run.RunMobTag;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Run mobs don't burn in daylight while their Run is active (SPEC.md section 7; vanilla decides by entity type tag, so
 * this is per mob).
 */
@Mixin(Mob.class)
public abstract class MobMixin {
	@Inject(method = "burnUndead", at = @At("HEAD"), cancellable = true)
	private void dungeons$runMobsDontBurn(CallbackInfo ci) {
		if (RunMobTag.sunproof(((Mob) (Object) this).entityTags())) {
			ci.cancel();
		}
	}
}
