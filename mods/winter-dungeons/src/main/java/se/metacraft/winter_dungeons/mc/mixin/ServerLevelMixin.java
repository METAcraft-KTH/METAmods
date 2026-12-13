package se.metacraft.winter_dungeons.mc.mixin;

import se.metacraft.winter_dungeons.mc.valley.ValleyMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * In the Dungeon's own dimension water doesn't freeze and snow doesn't settle (user, 2026-12-11; SPEC.md section 18): the
 * map stays as built. Players there always see a clear sky ({@code ValleyWeather}).
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
	/** Snowing all the time there, whatever the overworld's weather: players entering are told so by vanilla. */
	@Inject(method = "advanceWeatherCycle", at = @At("HEAD"), cancellable = true)
	private void dungeons$alwaysSnowingInTheValley(CallbackInfo ci) {
		ServerLevel level = (ServerLevel) (Object) this;
		if (ValleyMap.isValley(level)) {
			level.setRainLevel(1f);
			level.setThunderLevel(0f);
			ci.cancel();
		}
	}

	@Inject(method = "tickPrecipitation", at = @At("HEAD"), cancellable = true)
	private void dungeons$noIceNorSnowInTheValley(BlockPos pos, CallbackInfo ci) {
		if (ValleyMap.isValley((ServerLevel) (Object) this)) {
			ci.cancel();
		}
	}
}
