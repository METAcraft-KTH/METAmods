package se.metacraft.winter_dungeons.mc.mixin;

import se.metacraft.winter_dungeons.mc.jigsaw.Jigsaws;
import se.metacraft.winter_dungeons.mc.loot.LootCeremony;
import se.metacraft.winter_dungeons.mc.run.Spectating;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.network.protocol.game.ServerboundSpectatorActionPacket;
import net.minecraft.network.protocol.game.ServerboundTeleportToEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fallen spectators' packets (see {@code Spectating}) and left clicks (see {@code Jigsaws}). Packet handlers first run
 * on the netty thread, where {@code PacketUtils.ensureRunningOnSameThread} re-schedules them and throws, so these inject
 * right AFTER that call: they only ever run on the server thread.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
	private static final String ENSURE_SAME_THREAD = "Lnet/minecraft/network/protocol/PacketUtils;"
			+ "ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;"
			+ "Lnet/minecraft/server/level/ServerLevel;)V";

	@Shadow
	public ServerPlayer player;

	/** Every spectator left click sends this packet (with or without an entity): cycle targets instead. */
	@Inject(method = "handleSpectatorAction",
			at = @At(value = "INVOKE", target = ENSURE_SAME_THREAD, shift = At.Shift.AFTER), cancellable = true)
	private void dungeons$cycleInsteadOfSpectate(ServerboundSpectatorActionPacket packet, CallbackInfo ci) {
		if (Spectating.isManaged(this.player)) {
			ci.cancel();
			Spectating.cycle(this.player);
		} else if (LootCeremony.isWatching(this.player)) {
			ci.cancel();
		}
	}

	/** A left click at anything, also into the air. */
	@Inject(method = "handlePunch", at = @At(value = "INVOKE", target = ENSURE_SAME_THREAD, shift = At.Shift.AFTER))
	private void dungeons$punch(ServerboundPunchPacket packet, CallbackInfo ci) {
		Jigsaws.onPunch(this.player);
	}

	/** A left click with a spear sends this instead. */
	@Inject(method = "handlePlayerAction", at = @At(value = "INVOKE", target = ENSURE_SAME_THREAD, shift = At.Shift.AFTER))
	private void dungeons$stab(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
		if (packet.getAction() == ServerboundPlayerActionPacket.Action.STAB) {
			Jigsaws.onPunch(this.player);
		}
	}

	@Inject(method = "handleClientTickEnd", at = @At(value = "INVOKE", target = ENSURE_SAME_THREAD, shift = At.Shift.AFTER))
	private void dungeons$clientTickEnd(ServerboundClientTickEndPacket packet, CallbackInfo ci) {
		Jigsaws.onClientTickEnd(this.player);
	}

	/** The spectator hotbar teleport menu. */
	@Inject(method = "handleTeleportToEntityPacket",
			at = @At(value = "INVOKE", target = ENSURE_SAME_THREAD, shift = At.Shift.AFTER), cancellable = true)
	private void dungeons$noTeleportMenu(ServerboundTeleportToEntityPacket packet, CallbackInfo ci) {
		if (Spectating.isManaged(this.player) || LootCeremony.isWatching(this.player)) {
			ci.cancel();
		}
	}
}
