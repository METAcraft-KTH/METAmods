package se.metacraft.winter_dungeons.mc.mixin;

import net.minecraft.world.entity.Interaction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The size setters are private; the jigsaws are clicked through interaction entities. */
@Mixin(Interaction.class)
public interface InteractionAccessor {
	@Invoker("setWidth")
	void dungeons$setWidth(float width);

	@Invoker("setHeight")
	void dungeons$setHeight(float height);
}
