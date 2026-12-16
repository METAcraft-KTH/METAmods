package se.metacraft.winter_dungeons.mc.mixin;

import se.metacraft.winter_dungeons.mc.boss.ServerDifficulty;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanilla halves or raises damage to players by the server's difficulty; not that of Krampus and his minions. */
@Mixin(DamageSource.class)
public abstract class DamageSourceMixin {
	@Inject(method = "scalesWithDifficulty", at = @At("HEAD"), cancellable = true)
	private void dungeons$ignoreServerDifficulty(CallbackInfoReturnable<Boolean> cir) {
		if (ServerDifficulty.ignoredBy((DamageSource) (Object) this)) {
			cir.setReturnValue(false);
		}
	}
}
