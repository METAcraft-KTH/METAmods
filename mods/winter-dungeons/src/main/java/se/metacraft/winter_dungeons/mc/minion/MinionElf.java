package se.metacraft.winter_dungeons.mc.minion;

import se.metacraft.winter_dungeons.core.boss.MinionKind;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Evil Elf: quick stabs, Dagger Frenzy (three slashes), Present Bomb; jumps back after a frenzy. */
final class MinionElf extends KrampusMinion {
	private int fleeUntil;

	MinionElf(ServerLevel level, MinionHost host, boolean strong) {
		super(level, host, MinionKind.ELF, strong);
	}

	@Override
	boolean tryAct(ServerLevel level, double distance) {
		boolean sees = hasLineOfSight(prey);
		if (distance < 3.2 && sees && ready("frenzy", 110)) {
			begin("frenzy", "dagger_frenzy");
			sound(level, "entity.vindicator.celebrate", 1.2f, 1.8f);
		} else if (distance > 4 && distance < 15 && sees && ready("bomb", 150)) {
			begin("bomb", "present_bomb");
			sound(level, "entity.witch.celebrate", 1.2f, 1.7f);
		} else if (distance < 2.2 && sees && ready("stab", 16)) {
			begin("stab", "basic_attack");
		} else {
			return false;
		}
		return true;
	}

	@Override
	protected void act(ServerLevel level, List<ServerPlayer> foes, String action, int tick) {
		hold();
		switch (action) {
			case "stab" -> {
				if (tick < 5) {
					facePrey(20);
				} else if (tick <= 6) {
					slash(level, foes, 0.8);
				}
			}
			case "frenzy" -> {
				facePrey(18);
				if (tick >= 4 && tick <= 19 && prey != null && flatDistance(prey) > 1.4) {
					rush(0.3);
				}
				if (tick == 7 || tick == 12 || tick == 19) {
					struck.clear();
					sound(level, "entity.player.attack.sweep", 1f, 1.5f);
					slash(level, foes, tick == 19 ? 1.0 : 0.7);
				}
			}
			case "bomb" -> {
				if (tick < 18) {
					facePrey(20);
				}
				if (tick == 19 && prey != null) {
					Vec3 hand = bone("present");
					sound(level, "entity.snowball.throw", 1.2f, 0.7f);
					host.props().bomb(level, host.blamedFor(this), hand, prey.position(), damage(2.2), size());
				}
			}
			default -> {
				// taunt: only the cackle
			}
		}
		if (over()) {
			if (action.equals("frenzy")) {
				fleeUntil = tickCount + 30;
				Vec3 back = ahead(-0.6);
				setDeltaMovement(back.x, 0.35, back.z);
			}
			if (action.equals("bomb") && ready("taunt", 200)) {
				begin("taunt", "taunt");
				sound(level, "entity.witch.ambient", 1.2f, 1.8f);
				return;
			}
			done(action.equals("stab") ? 4 : 14);
		}
	}

	private void slash(ServerLevel level, List<ServerPlayer> foes, double factor) {
		for (ServerPlayer player : foes) {
			if (inCone(player, 2.6, 70) && struck.add(player.getUUID())) {
				player.damageCooldownTime = 0; // every slash counts
				strike(level, player, factor);
				sound(level, "entity.player.attack.crit", 0.8f, 1.4f);
				level.sendParticles(ParticleTypes.SWEEP_ATTACK, player.getX(), player.getY() + 1, player.getZ(), 1, 0.2, 0.2, 0.2, 0);
			}
		}
	}

	@Override
	double near() {
		return tickCount < fleeUntil ? 7 : 0;
	}

	@Override
	double far() {
		return tickCount < fleeUntil ? 9 : 1.5;
	}

	@Override
	protected String moveAnimation(boolean fast) {
		return fast ? "run" : "walk";
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.WITCH_AMBIENT;
	}

	@Override
	public float getVoicePitch() {
		return 1.8f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.VEX_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.VEX_DEATH;
	}
}
