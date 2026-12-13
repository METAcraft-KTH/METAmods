package se.metacraft.winter_dungeons.mc.mixin;

import se.metacraft.winter_dungeons.core.run.RunMobTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Run entities are never saved (SPEC.md section 16), neither with their chunk nor riding something that is. */
@Mixin(Entity.class)
public abstract class EntityMixin {
	@Inject(method = "shouldBeSaved", at = @At("HEAD"), cancellable = true)
	private void dungeons$runEntitiesAreNotSaved(CallbackInfoReturnable<Boolean> cir) {
		if (RunMobTag.isRunEntity(((Entity) (Object) this).entityTags())) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "saveAsPassenger", at = @At("HEAD"), cancellable = true)
	private void dungeons$norAsPassengers(ValueOutput output, CallbackInfoReturnable<Boolean> cir) {
		if (RunMobTag.isRunEntity(((Entity) (Object) this).entityTags())) {
			cir.setReturnValue(false);
		}
	}
}
