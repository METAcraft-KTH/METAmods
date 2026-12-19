package se.metacraft.winter_dungeons.mc.mixin;

import se.metacraft.winter_dungeons.mc.util.ResourcePack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** With no resource pack in {@code server.properties}, vanilla offers joining players the mod's pack. */
@Mixin(DedicatedServer.class)
public abstract class DedicatedServerMixin {
	@Inject(method = "getServerResourcePack", at = @At("RETURN"), cancellable = true)
	private void dungeons$offerPack(CallbackInfoReturnable<Optional<MinecraftServer.ServerResourcePackInfo>> cir) {
		if (cir.getReturnValue().isEmpty()) {
			cir.setReturnValue(ResourcePack.offer());
		}
	}
}
