package se.metacraft.winter_dungeons.mc.mixin;

import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Vanilla only has {@code setPersistenceRequired()}; Run mobs need it turned off again when their Run ends. */
@Mixin(Mob.class)
public interface MobAccessor {
	@Accessor("persistenceRequired")
	void dungeons$setPersistenceRequired(boolean persistenceRequired);
}
