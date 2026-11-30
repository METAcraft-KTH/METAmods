package se.metacraft.endopening;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/**
 * The moment the portal lights: when the last eye is in the world goes dark and silent, holds there with only a slow
 * heartbeat, and then, all at once, there is one white flash and the portal is lit. This holds the timing, and what the
 * dark takes from the sound. The dark is the game's own Darkness effect.
 */
final class Finale {

	/** Ticks after the last eye lands that the dark starts to fall, and when the heartbeat starts, which is the dark's middle. */
	private static final int DARK_AT = 6, BEATS_FROM = DARK_AT + 18;
	/** Ticks from the last eye landing to the portal lighting. */
	static final int STRIKE = 70;
	/** Ticks the flash takes to fade. */
	private static final int FLASH_FADE = 30;
	/** Ticks between heartbeats. */
	private static final int HEARTBEAT = 22;
	private static final float HEARD_BY = 0.3f;

	private Finale() {
	}

	/** How white the screen is, 0 to 1, this many ticks after the portal lit: all at once, then fading. */
	static float flash(long lit) {
		float left = Math.max(0, 1 - lit / (float) FLASH_FADE);
		return left * left;
	}

	/**
	 * Darkens and silences the players near the portal while it is dark, bar a heartbeat of its own that is let through. The
	 * dark is given to whoever is near without it, so someone arriving late gets it too.
	 */
	static void tick(ServerLevel level, BlockPos portal, long elapsed) {
		long rel = elapsed - Eyes.ALL_IN;
		if (rel < DARK_AT || rel >= STRIKE) return;
		if (elapsed % 10 == 0) {
			for (var player : level.players()) {
				if (Nearness.of(player, portal) < HEARD_BY) continue;
				if (!player.hasEffect(MobEffects.DARKNESS)) {
					player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, (int) (STRIKE - rel) + 40, 0, false, false, false));
				}
				// The heartbeat is on the voice category, which nothing else in the event uses, so it survives this.
				for (var source : SoundSource.values()) {
					if (source != SoundSource.VOICE) player.connection.send(new ClientboundStopSoundPacket(null, source));
				}
			}
		}
		long beats = rel - BEATS_FROM;
		if (beats >= 0 && beats % HEARTBEAT == 0) {
			level.playSound(null, portal, SoundEvents.WARDEN_HEARTBEAT, SoundSource.VOICE, 8f, 0.8f);
		}
	}

	/** The dark lifts as the portal lights. */
	static void lift(MinecraftServer server) {
		for (var player : server.getPlayerList().getPlayers()) {
			player.removeEffect(MobEffects.DARKNESS);
		}
	}

	/** The boom as the portal lights. */
	static void boom(ServerLevel level, BlockPos portal) {
		level.playSound(null, portal, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.MASTER, 30f, 0.5f);
	}
}
