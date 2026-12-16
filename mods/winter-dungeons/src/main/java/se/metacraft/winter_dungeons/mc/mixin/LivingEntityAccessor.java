package se.metacraft.winter_dungeons.mc.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether it has died, as opposed to being removed: also true for a creeper that exploded. */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
	@Accessor("dead")
	boolean dungeons$isDead();
}
