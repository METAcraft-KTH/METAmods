package se.metacraft.winter_dungeons.mc.minion;

import se.metacraft.winter_dungeons.core.boss.MinionKind;
import se.metacraft.winter_dungeons.mc.boss.KrampusEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.List;

/** Cursed Caroler: support; Cursed Carol (empowers Krampus and the minions near it), Screeching Note (blast). */
final class MinionCaroler extends KrampusMinion {
	private static final int SONG_TICKS = 140;
	private static final double SONG_REACH = 16;
	private static final double SCREECH_REACH = 7;
	/** A minor tune, as note block pitches. */
	private static final float[] TUNE = {0.71f, 0.84f, 0.94f, 0.84f, 1.06f, 0.94f, 0.84f, 0.67f};

	private int songLeft;

	MinionCaroler(ServerLevel level, MinionHost host, boolean strong) {
		super(level, host, MinionKind.CAROLER, strong);
	}

	@Override
	boolean tryAct(ServerLevel level, double distance) {
		boolean sees = hasLineOfSight(prey);
		if (distance < SCREECH_REACH - 1 && sees && ready("screech", 130)) {
			begin("screech", "screeching_note");
			sound(level, "entity.warden.sonic_charge", 1.5f, 1.5f);
		} else if (ready("carol", 300)) {
			songLeft = SONG_TICKS;
			begin("open", "cursed_carol_start");
		} else if (distance < 2.4 && sees && ready("lantern", 24)) {
			begin("lantern", "basic_attack");
		} else {
			return false;
		}
		return true;
	}

	@Override
	protected void act(ServerLevel level, List<ServerPlayer> foes, String action, int tick) {
		hold();
		switch (action) {
			case "lantern" -> {
				if (tick < 7) {
					facePrey(14);
				} else if (tick >= 8 && tick <= 9) {
					for (ServerPlayer player : foes) {
						if (inCone(player, 3, 70) && struck.add(player.getUUID()) && strike(level, player, 1)) {
							player.igniteForSeconds(2);
							sound(level, "block.lantern.break", 1.2f, 0.8f);
						}
					}
				}
			}
			case "screech" -> screech(level, foes, tick);
			case "open" -> {
				if (over()) {
					begin("carol", "cursed_carol_loop");
				}
				return;
			}
			case "carol" -> {
				carol(level, tick);
				return;
			}
			default -> {
				// close: only the animation
			}
		}
		if (over()) {
			done(16);
		}
	}

	private void carol(ServerLevel level, int tick) {
		if (tick % 5 == 0) {
			float pitch = TUNE[tick / 5 % TUNE.length];
			sound(level, "block.note_block.flute", 2f, pitch);
			if (tick % 10 == 0) {
				sound(level, "block.note_block.bell", 1.2f, pitch);
			}
			level.sendParticles(ParticleTypes.NOTE, getX(), getY() + 2, getZ(), 4, 1.5, 0.6, 1.5, 1);
		}
		if (tick % 10 == 0) {
			host.empower(this, SONG_REACH, 30);
			KrampusEffects.circle(level, ParticleTypes.NOTE, position(), 2 + tick % 40 / 5.0, 0.5);
		}
		if (--songLeft <= 0) {
			begin("close", "cursed_carol_end");
		}
	}

	private void screech(ServerLevel level, List<ServerPlayer> foes, int tick) {
		if (tick < 16) {
			facePrey(14);
			if (tick % 4 == 0) {
				KrampusEffects.circle(level, KrampusEffects.RED, position(), SCREECH_REACH, 1);
			}
		} else if (tick == 17) {
			sound(level, "entity.warden.sonic_boom", 2f, 1.4f);
			sound(level, "entity.ghast.scream", 1.5f, 1.2f);
			level.sendParticles(ParticleTypes.SONIC_BOOM, getX(), getY() + 1.6, getZ(), 1, 0, 0, 0, 0);
			for (ServerPlayer player : foes) {
				if (distanceTo(player) < SCREECH_REACH && hasLineOfSight(player) && strike(level, player, 1.4)) {
					KrampusEffects.throwBack(player, position(), 0.7, 0.3);
					player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 120, 0, false, false), this);
					player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1, false, false), this);
				}
			}
		} else if (tick > 17 && tick < 32 && tick % 3 == 0) {
			KrampusEffects.circle(level, ParticleTypes.CLOUD, position(), (tick - 16) * 0.5, 0.8);
		}
	}

	@Override
	double near() {
		return 6;
	}

	@Override
	double far() {
		return 12;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		// A musical box, not a voice (user, 2026-12-12: it sounded like a zombie).
		return SoundEvents.NOTE_BLOCK_CHIME.value();
	}

	@Override
	public float getVoicePitch() {
		return 1.4f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.NOTE_BLOCK_BIT.value();
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.BELL_BLOCK;
	}
}
