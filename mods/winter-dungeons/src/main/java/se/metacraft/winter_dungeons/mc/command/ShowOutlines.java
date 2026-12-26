package se.metacraft.winter_dungeons.mc.command;

import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.setup.OutlineDot;
import se.metacraft.winter_dungeons.core.setup.OutlinePart;
import se.metacraft.winter_dungeons.core.setup.SetupOutline;
import se.metacraft.winter_dungeons.core.setup.ShowToggles;
import se.metacraft.winter_dungeons.core.setup.ZoneOutline;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.util.Chat;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * {@code /dungeon <name> show} (SPEC.md section 8): every {@link #REFRESH_TICKS} ticks, sends each admin
 * with {@code show} on the particle outline of their shown Dungeons, as packets to that admin only, and
 * names the Trigger they stand in on their action bar. State is {@link DungeonsServer#showToggles()}.
 */
public final class ShowOutlines {
	public static final int REFRESH_TICKS = 10;
	private static final float DUST_SCALE = 1.0f;
	private static final Map<OutlinePart, DustParticleOptions> DUST = new EnumMap<>(OutlinePart.class);
	private static final Map<ZoneOutline, DustParticleOptions> ZONE_DUST = new EnumMap<>(ZoneOutline.class);

	static {
		for (OutlinePart part : OutlinePart.values()) {
			DUST.put(part, new DustParticleOptions(part.rgb(), DUST_SCALE));
		}
		for (ZoneOutline colour : ZoneOutline.values()) {
			ZONE_DUST.put(colour, new DustParticleOptions(colour.rgb(), DUST_SCALE));
		}
	}

	private ShowOutlines() {
	}

	/** Flips {@code show} for this admin; returns whether it is now on. */
	static boolean toggle(ServerPlayer admin, Dungeon dungeon) {
		return DungeonsServer.get().showToggles().toggle(admin.getUUID(), dungeon.name());
	}

	/** {@code ServerPlayerEvents.LEAVE}: outlines stop at logout. */
	public static void onLeave(ServerPlayer player) {
		DungeonsServer state = DungeonsServer.current();
		if (state != null) {
			state.showToggles().forget(player.getUUID());
		}
	}

	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % REFRESH_TICKS != 0) {
			return;
		}
		DungeonsServer state = DungeonsServer.get();
		ShowToggles toggles = state.showToggles();
		for (UUID id : toggles.admins()) {
			ServerPlayer admin = server.getPlayerList().getPlayer(id);
			if (admin == null) {
				toggles.forget(id);
				continue;
			}
			List<String> shown = toggles.shownTo(id);
			List<MutableComponent> inside = new ArrayList<>();
			for (String name : shown) {
				Optional<Dungeon> dungeon = state.dungeons().get(name);
				if (dungeon.isEmpty()) {
					continue;
				}
				SetupOutline outline = SetupOutline.of(dungeon.get());
				String dimension = RunController.dimensionOf(admin);
				send(admin, outline.dotsNear(dimension, admin.getX(), admin.getY(), admin.getZ()));
				outline.triggerAt(dimension, admin.getX(), admin.getY(), admin.getZ())
						.ifPresent(trigger -> inside.add(triggerLabel(dungeon.get().name(), trigger, shown.size() > 1)));
			}
			// Participants already have the Run timer there; don't make it flicker.
			if (!inside.isEmpty() && admin.getAttached(RunController.PARTICIPANT) == null) {
				MutableComponent bar = Component.empty();
				for (int i = 0; i < inside.size(); i++) {
					bar.append(i == 0 ? Component.empty() : Component.literal("  "));
					bar.append(inside.get(i));
				}
				admin.sendOverlayMessage(bar);
			}
		}
	}

	/** {@code Trigger hall}, or {@code Winter · Trigger hall} when several Dungeons are shown. */
	private static MutableComponent triggerLabel(String dungeon, String trigger, boolean withDungeon) {
		MutableComponent label = Component.empty();
		if (withDungeon) {
			label.append(Chat.dungeonName(dungeon)).append(Component.literal(" · ").withStyle(ChatFormatting.GRAY));
		}
		return label.append(Component.literal("Trigger ").withStyle(ChatFormatting.GRAY))
				.append(Component.literal(trigger).withStyle(ChatFormatting.YELLOW));
	}

	/**
	 * The Queue Zone outline for one player standing in it (SPEC.md section 13), drawn like {@code show}'s
	 * Queue Zone box but in the {@link ZoneOutline} colour. Call every {@link #REFRESH_TICKS} ticks.
	 */
	public static void sendZoneOutline(ServerPlayer player, SetupOutline zone, ZoneOutline colour) {
		DustParticleOptions dust = ZONE_DUST.get(colour);
		send(player, zone.dotsNear(RunController.dimensionOf(player), player.getX(), player.getY(), player.getZ()),
				dot -> dust);
	}

	/** What an admin has selected, for them alone. */
	static void sendSelection(ServerPlayer admin, SetupOutline selection) {
		send(admin, selection.dotsNear(RunController.dimensionOf(admin), admin.getX(), admin.getY(), admin.getZ()));
	}

	private static void send(ServerPlayer admin, List<OutlineDot> dots) {
		send(admin, dots, dot -> DUST.get(dot.part()));
	}

	/** One bundle per outline per refresh; {@link SetupOutline#MAX_DOTS} keeps it far below the bundle limit. */
	private static void send(ServerPlayer player, List<OutlineDot> dots, Function<OutlineDot, DustParticleOptions> dust) {
		if (dots.isEmpty()) {
			return;
		}
		List<Packet<? super ClientGamePacketListener>> packets = new ArrayList<>(dots.size());
		for (OutlineDot dot : dots) {
			// overrideLimiter: the client would otherwise drop particles beyond 32 blocks (we cull at 48).
			packets.add(new ClientboundLevelParticlesPacket(dust.apply(dot), true, true,
					dot.x(), dot.y(), dot.z(), 0f, 0f, 0f, 0f, 1));
		}
		player.connection.send(new ClientboundBundlePacket(packets));
	}
}
