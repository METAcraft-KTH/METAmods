package se.metacraft.winter_dungeons.mc.mixin;

import com.mojang.math.Transformation;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Display setters are private: the board sign always faces the player, Krampus' bones move every tick. */
@Mixin(Display.class)
public interface DisplayAccessor {
	@Invoker("setBillboardConstraints")
	void dungeons$setBillboardConstraints(Display.BillboardConstraints constraints);

	@Invoker("setTransformation")
	void dungeons$setTransformation(Transformation transformation);

	@Invoker("setTransformationInterpolationDuration")
	void dungeons$setTransformationInterpolationDuration(int ticks);

	@Invoker("setPosRotInterpolationDuration")
	void dungeons$setPosRotInterpolationDuration(int ticks);

	@Invoker("setViewRange")
	void dungeons$setViewRange(float range);

	@Invoker("setBrightnessOverride")
	void dungeons$setBrightnessOverride(Brightness brightness);

	@Invoker("setGlowColorOverride")
	void dungeons$setGlowColorOverride(int rgb);

	@Accessor("DATA_TRANSFORMATION_INTERPOLATION_START_DELTA_TICKS_ID")
	static EntityDataAccessor<Integer> dungeons$interpolationStart() {
		throw new AssertionError();
	}
}
