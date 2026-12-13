package se.metacraft.winter_dungeons.mc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import se.metacraft.winter_dungeons.mc.loot.LootCeremony;
import se.metacraft.winter_dungeons.mc.run.Spectating;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.OptionalInt;

/** Fallen spectators (see {@code Spectating}): no leaving a locked camera, no menus. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
	/**
	 * {@code ServerPlayer.tick()}: while the camera is another entity, sneaking ({@code wantsToStopRiding})
	 * detaches it. That is the only player-driven way out of the camera, so it does nothing while locked.
	 */
	@WrapOperation(method = "tick",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;wantsToStopRiding()Z"))
	private boolean dungeons$noDismountWhileLocked(ServerPlayer self, Operation<Boolean> original) {
		return !Spectating.isLocked(self) && !LootCeremony.isWatching(self) && original.call(self);
	}

	/** Safety net for every container route a fallen spectator could reach (lock and fallback). */
	@Inject(method = "openMenu", at = @At("HEAD"), cancellable = true)
	private void dungeons$noMenusWhileFallen(MenuProvider provider, CallbackInfoReturnable<OptionalInt> cir) {
		if (Spectating.isManaged((ServerPlayer) (Object) this)) {
			cir.setReturnValue(OptionalInt.empty());
		}
	}
}
