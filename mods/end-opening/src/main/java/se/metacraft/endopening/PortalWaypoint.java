package se.metacraft.endopening;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundTrackedWaypointPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.waypoints.Waypoint;
import net.minecraft.world.waypoints.WaypointStyleAsset;
import net.minecraft.world.waypoints.WaypointStyleAssets;
import net.minecraft.world.waypoints.WaypointTransmitter;
import se.metacraft.lib.METAcraftLib;

import java.util.Optional;
import java.util.UUID;

/** A locator bar waypoint at the portal frame, shown to every player in the level at any distance. */
public class PortalWaypoint implements WaypointTransmitter {

	private static final ResourceKey<WaypointStyleAsset> STYLE = ResourceKey.create(
			WaypointStyleAssets.ROOT_ID, Identifier.fromNamespaceAndPath(METAcraftLib.NAMESPACE, "end_eye")
	);

	private final UUID id = UUID.randomUUID();
	private final Waypoint.Icon icon = new Waypoint.Icon();
	private final BlockPos pos;

	public PortalWaypoint(BlockPos pos) {
		this.pos = pos;
		icon.style = STYLE;
		// without a colour the client tints the sprite with one picked from the waypoint's id
		icon.color = Optional.of(0xFFFFFF);
	}

	@Override
	public boolean isTransmittingWaypoint() {
		return true;
	}

	@Override
	public Optional<Connection> makeWaypointConnectionWith(ServerPlayer player) {
		return Optional.of(new Connection() {
			@Override
			public void connect() {
				player.connection.send(ClientboundTrackedWaypointPacket.addWaypointPosition(id, icon, pos));
			}

			@Override
			public void disconnect() {
				player.connection.send(ClientboundTrackedWaypointPacket.removeWaypoint(id));
			}

			@Override
			public void update() {
			}

			@Override
			public boolean isBroken() {
				return false;
			}
		});
	}

	@Override
	public Icon waypointIcon() {
		return icon;
	}
}
