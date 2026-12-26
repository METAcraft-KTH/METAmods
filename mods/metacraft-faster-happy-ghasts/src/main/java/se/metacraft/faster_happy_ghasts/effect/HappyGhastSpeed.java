package se.metacraft.faster_happy_ghasts.effect;

import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import se.metacraft.faster_happy_ghasts.FasterHappyGhasts;

public final class HappyGhastSpeed {
	private static final double SPEED_PER_LEVEL = 0.55;

	public static final Identifier MODIFIER_ID = FasterHappyGhasts.getID("happy_ghast_speed");

	private HappyGhastSpeed() {
	}

	public static void sync(LivingEntity entity) {
		if (!(entity instanceof HappyGhast) || entity.level().isClientSide()) {
			return;
		}
		AttributeInstance flyingSpeed = entity.getAttribute(Attributes.FLYING_SPEED);
		if (flyingSpeed == null) return;

		MobEffectInstance speed = entity.getEffect(MobEffects.SPEED);
		if (speed == null) {
			flyingSpeed.removeModifier(MODIFIER_ID);
			return;
		}
		flyingSpeed.addOrReplacePermanentModifier(new AttributeModifier(
				MODIFIER_ID,
				SPEED_PER_LEVEL * (speed.getAmplifier() + 1),
				AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
		));
	}
}
