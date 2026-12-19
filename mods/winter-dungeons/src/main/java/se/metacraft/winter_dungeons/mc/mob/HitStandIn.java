package se.metacraft.winter_dungeons.mc.mob;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.EntityAttachment;
import eu.pb4.polymer.virtualentity.api.data.EntityData;
import eu.pb4.polymer.virtualentity.api.elements.SimpleEntityElement;
import eu.pb4.polymer.virtualentity.api.elements.VirtualElement;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * What clients hit of a mob they see as a model: an invisible piglin that exists only for them, as tall as the mob's box
 * and as wide (the mobs have a piglin's box, scaled). A blow or a click on it is the mob's. As nether-rifts does it, and
 * not the interaction entity BIL would use: aiming at one of those keeps clients from raising a shield or eating.
 *
 * <p>Spectators don't get it: they see invisible mobs as ghosts, and can't hit anything.
 */
public final class HitStandIn extends ElementHolder {
	private final LivingEntity mob;
	private final SimpleEntityElement piglin = new SimpleEntityElement(EntityTypes.PIGLIN);
	/** Everybody near enough to see the mob, spectators too. */
	private final Set<ServerGamePacketListenerImpl> near = new LinkedHashSet<>();
	private float scale;

	private HitStandIn(LivingEntity mob) {
		this.mob = mob;
		this.scale = scaleNow();
		piglin.setInvisible(true);
		piglin.getSyncedData().set(EntityData.SILENT, true);
		piglin.getSyncedData().set(EntityData.NO_GRAVITY, true);
		piglin.setInteractionHandler(VirtualElement.InteractionHandler.redirect(mob));
		addElement(piglin);
	}

	/** For a mob that is in the world; it goes when the mob dies or goes. */
	public static HitStandIn attach(LivingEntity mob) {
		HitStandIn standIn = new HitStandIn(mob);
		EntityAttachment.ofTicking(standIn, mob);
		return standIn;
	}

	/** Its id on clients, or the mob's own once the mob is dying. */
	public int id() {
		return piglin.getHolder() == this ? piglin.getEntityId() : mob.getId();
	}

	@Override
	public boolean startWatching(ServerGamePacketListenerImpl player) {
		near.add(player);
		return !player.getPlayer().isSpectator() && super.startWatching(player);
	}

	@Override
	public boolean stopWatching(ServerGamePacketListenerImpl player) {
		near.remove(player);
		return super.stopWatching(player);
	}

	@Override
	protected void onTick() {
		if (piglin.getHolder() != this) {
			return;
		}
		if (mob.isDeadOrDying()) {
			removeElement(piglin); // no target any more
			return;
		}
		for (ServerGamePacketListenerImpl player : near) {
			// Either does nothing if it is so already.
			if (player.getPlayer().isSpectator()) {
				super.stopWatching(player);
			} else {
				super.startWatching(player);
			}
		}
		piglin.setOnFire(mob.isOnFire());
		if (scale != scaleNow()) {
			scale = scaleNow();
			sendPacket(scalePacket());
		}
	}

	private float scaleNow() {
		return mob.getBbHeight() / EntityTypes.PIGLIN.getHeight();
	}

	private ClientboundUpdateAttributesPacket scalePacket() {
		AttributeInstance attribute = new AttributeInstance(Attributes.SCALE, instance -> { });
		attribute.setBaseValue(scale);
		return new ClientboundUpdateAttributesPacket(piglin.getEntityId(), List.of(attribute));
	}

	@Override
	protected void startWatchingExtraPackets(ServerGamePacketListenerImpl player,
			Consumer<Packet<ClientGamePacketListener>> packets) {
		super.startWatchingExtraPackets(player, packets);
		if (piglin.getHolder() == this) {
			packets.accept(scalePacket());
		}
	}
}
