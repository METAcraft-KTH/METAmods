package se.metacraft.winter_dungeons.mc.mixin;

import com.mojang.authlib.GameProfile;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import se.metacraft.winter_dungeons.mc.run.TabTimers;

/** The Run's time in the tab list. After metacraft-lib's mixin (priority), which puts custom names into the entry. */
@Mixin(value = ClientboundPlayerInfoUpdatePacket.Entry.class, priority = 1100)
public abstract class PlayerInfoEntryMixin {
	@Shadow
	@Final
	private GameProfile profile;

	@Mutable
	@Shadow
	@Final
	@Nullable
	private Component displayName;

	@Inject(method = "<init>(Lnet/minecraft/server/level/ServerPlayer;)V", at = @At("RETURN"))
	private void dungeons$timeLeft(ServerPlayer player, CallbackInfo ci) {
		this.displayName = TabTimers.name(player, this.profile.name(), this.displayName);
	}
}
