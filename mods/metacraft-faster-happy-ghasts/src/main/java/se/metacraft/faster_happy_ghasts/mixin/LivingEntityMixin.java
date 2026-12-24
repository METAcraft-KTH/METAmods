package se.metacraft.faster_happy_ghasts.mixin;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import se.metacraft.faster_happy_ghasts.effect.HappyGhastSpeed;

import java.util.Collection;

@Mixin(LivingEntity.class)
public class LivingEntityMixin {
	@Inject(method = "onEffectAdded", at = @At("TAIL"))
	private void fasterHappyGhasts$onEffectAdded(MobEffectInstance effect, Entity source, CallbackInfo ci) {
		HappyGhastSpeed.sync((LivingEntity) (Object) this);
	}

	@Inject(method = "onEffectUpdated", at = @At("TAIL"))
	private void fasterHappyGhasts$onEffectUpdated(
			MobEffectInstance effect, boolean doRefreshAttributes, Entity source, CallbackInfo ci
	) {
		HappyGhastSpeed.sync((LivingEntity) (Object) this);
	}

	@Inject(method = "onEffectsRemoved", at = @At("TAIL"))
	private void fasterHappyGhasts$onEffectsRemoved(Collection<MobEffectInstance> effects, CallbackInfo ci) {
		HappyGhastSpeed.sync((LivingEntity) (Object) this);
	}

	@Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
	private void fasterHappyGhasts$afterLoad(ValueInput input, CallbackInfo ci) {
		HappyGhastSpeed.sync((LivingEntity) (Object) this);
	}
}
