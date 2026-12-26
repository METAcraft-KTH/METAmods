package se.metacraft.endopening;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Anyone falling far enough in the shaft to be hurt glides the rest of the way down instead, with slow falling and a faint
 * trail of portal particles, and lands softly. Hops along the path are left alone.
 */
final class Glide {

	private final Set<UUID> gliding = new HashSet<>();

	void tick(ServerLevel level, Shaft shaft, long now) {
		for (var player : level.players()) {
			boolean wasGliding = gliding.contains(player.getUUID());
			if (player.isSpectator() || !shaft.contains(player.position())) {
				gliding.remove(player.getUUID());
				continue;
			}
			if (player.onGround() || player.isInWater() || player.getAbilities().flying) {
				if (wasGliding) {
					gliding.remove(player.getUUID());
					player.removeEffect(MobEffects.SLOW_FALLING);
					level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 0.1, player.getZ(), 8, 0.4, 0.05, 0.4, 0.03);
					level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.25f, 0.6f);
				}
				continue;
			}
			if (!wasGliding) {
				if (player.fallDistance <= player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE)) continue;
				gliding.add(player.getUUID());
				level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDER_EYE_LAUNCH, SoundSource.PLAYERS, 0.25f, 0.6f);
			}
			// The server keeps counting fall distance for players under slow falling, so it is cleared here.
			player.fallDistance = 0;
			if (!wasGliding || now % 10 == 0) {
				player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 20, 0, true, false, false));
			}
			if (now % 4 == 0) {
				double angle = now * 0.5;
				level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX() + Math.cos(angle) * 0.7, player.getY() + 0.3, player.getZ() + Math.sin(angle) * 0.7, 0, 0, 0.1, 0, 1);
			}
		}
	}
}
