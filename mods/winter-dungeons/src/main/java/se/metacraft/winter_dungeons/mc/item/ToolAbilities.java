package se.metacraft.winter_dungeons.mc.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import se.metacraft.winter_dungeons.core.item.ToolAbility;
import se.metacraft.winter_dungeons.core.util.Clock;
import se.metacraft.winter_dungeons.mc.run.RunController;

import java.util.HashMap;
import java.util.Map;

/**
 * Who uses which tool's power, and until when they can't again (SPEC.md section 23). Saved with the player, so neither
 * logging out, dying nor a second tool shortens a cooldown. Vanilla's item cooldown only shows it.
 */
public final class ToolAbilities {
	private static final Codec<ToolAbility.Use> USE = RecordCodecBuilder.create(instance -> instance.group(
			Codec.LONG.fieldOf("active_until").forGetter(ToolAbility.Use::activeUntil),
			Codec.LONG.fieldOf("ready_at").forGetter(ToolAbility.Use::readyAt)
	).apply(instance, ToolAbility.Use::new));
	private static final AttachmentType<Map<String, ToolAbility.Use>> USES = AttachmentRegistry.create(
			DungeonItems.id("tool_abilities"),
			builder -> builder.persistent(Codec.unboundedMap(Codec.STRING, USE)).copyOnDeath());

	private ToolAbilities() {
	}

	/** Loads the class, so that the attachment is registered before any player is. */
	static void init() {
	}

	private static ToolAbility.Use of(ServerPlayer player, ToolAbility ability) {
		Map<String, ToolAbility.Use> uses = player.getAttached(USES);
		return uses == null ? ToolAbility.Use.NONE : uses.getOrDefault(ability.item(), ToolAbility.Use.NONE);
	}

	static boolean isActive(ServerPlayer player, ToolAbility ability) {
		return of(player, ability).isActive(player.level().getGameTime());
	}

	/** Starts the power unless it is in use or on cooldown. */
	static boolean start(ServerPlayer player, ToolAbility ability) {
		long now = player.level().getGameTime();
		if (!of(player, ability).isReady(now)) {
			return false;
		}
		Map<String, ToolAbility.Use> uses = new HashMap<>(player.getAttachedOrElse(USES, Map.of()));
		uses.put(ability.item(), ability.start(now));
		player.setAttached(USES, Map.copyOf(uses));
		play(player, SoundEvents.BEACON_ACTIVATE);
		return true;
	}

	public static void tick(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!player.hasAttached(USES)) {
				continue;
			}
			long now = player.level().getGameTime();
			for (ToolAbility ability : ToolAbility.values()) {
				ToolAbility.Use use = of(player, ability);
				if (use.isActive(now)) {
					showTimeLeft(player, ability, use.activeUntil() - now);
				} else if (use.isCoolingDown(now)) {
					if (now == use.activeUntil()) {
						play(player, SoundEvents.BEACON_DEACTIVATE);
					}
					showCooldown(player, ability, use.readyAt() - now);
				}
			}
		}
	}

	private static void showTimeLeft(ServerPlayer player, ToolAbility ability, long ticks) {
		// Participants already have the Run timer there.
		if (ticks % RunController.ACTION_BAR_REFRESH_TICKS == 0 && !player.hasAttached(RunController.PARTICIPANT)
				&& player.isHolding(DungeonItems.of(ability))) {
			player.sendOverlayMessage(Component.literal(ability.title()).withStyle(ChatFormatting.GOLD)
					.append(Component.literal(" · " + Clock.format(ticks)).withStyle(ChatFormatting.WHITE)));
		}
	}

	/** Starts vanilla's cooldown if it isn't running: when the power ends, and after logging in or respawning. */
	private static void showCooldown(ServerPlayer player, ToolAbility ability, long ticks) {
		Item item = DungeonItems.of(ability);
		if (!player.getCooldowns().isOnCooldown(item.getDefaultInstance())) {
			player.getCooldowns().addCooldown(DungeonItems.id(ability.item()), (int) ticks);
		}
	}

	private static void play(ServerPlayer player, SoundEvent sound) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 0.7f, 1.6f);
	}
}
