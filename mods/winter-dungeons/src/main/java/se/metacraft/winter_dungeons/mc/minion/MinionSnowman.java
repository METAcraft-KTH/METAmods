package se.metacraft.winter_dungeons.mc.minion;

import se.metacraft.winter_dungeons.core.boss.MinionKind;
import se.metacraft.winter_dungeons.mc.boss.KrampusEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Evil Snowman: keeps its distance; Snowball Barrage (four big snowballs), Frozen Ground (an icy area). */
final class MinionSnowman extends KrampusMinion {
	/** How long before each throw it stops aiming: walking on is enough to dodge. */
	private static final int AIM_BEFORE = 7;
	/** How far a snowball goes astray, per block it flies. */
	private static final double SPREAD = 0.06;

	private Vec3 aim;

	MinionSnowman(ServerLevel level, MinionHost host, boolean strong) {
		super(level, host, MinionKind.SNOWMAN, strong);
	}

	@Override
	boolean tryAct(ServerLevel level, double distance) {
		boolean sees = hasLineOfSight(prey);
		if (distance < 2.4 && sees && ready("claw", 24)) {
			begin("claw", "basic_attack");
		} else if (distance < 11 && sees && ready("ground", 190)) {
			begin("ground", "frozen_ground");
			sound(level, "entity.polar_bear.warning", 1.2f, 0.8f);
		} else if (distance > 3 && distance < 18 && sees && ready("barrage", 110)) {
			begin("barrage", "snowball_barrage");
			sound(level, "entity.snow_golem.ambient", 1.5f, 0.5f);
		} else {
			return false;
		}
		return true;
	}

	@Override
	protected void act(ServerLevel level, List<ServerPlayer> foes, String action, int tick) {
		hold();
		switch (action) {
			case "claw" -> {
				if (tick < 8) {
					facePrey(16);
				} else if (tick <= 10) {
					for (ServerPlayer player : foes) {
						if (inCone(player, 3, 75) && struck.add(player.getUUID()) && strike(level, player, 1)) {
							KrampusEffects.throwBack(player, position(), 0.5, 0.25);
							sound(level, "entity.player.attack.strong", 1f, 0.8f);
						}
					}
				}
			}
			case "barrage" -> {
				facePrey(16);
				if (prey != null && throwsAt(tick + AIM_BEFORE)) {
					aim = prey.position().add(0, 0.9, 0);
				}
				if (aim != null && throwsAt(tick)) {
					Vec3 hand = bone("snowball");
					double off = hand.distanceTo(aim) * SPREAD;
					Vec3 target = aim.add(getRandom().nextGaussian() * off, 0, getRandom().nextGaussian() * off);
					sound(level, "entity.snow_golem.shoot", 1.5f, 0.6f);
					host.props().snowball(level, this, hand, target, damage(0.9), size());
				}
			}
			default -> {
				if (tick < 15) {
					facePrey(16);
				}
				if (tick == 19) {
					sound(level, "item.mace.smash_ground", 1.5f, 0.8f);
					sound(level, "block.glass.break", 1.5f, 0.6f);
					// At its own feet when they are close, otherwise under its target.
					Vec3 at = prey == null || flatDistance(prey) < 3.5 ? position() : prey.position();
					Vec3 way = at.subtract(position());
					for (int i = 1; i < 12; i++) {
						Vec3 on = position().add(way.scale(i / 12.0));
						level.sendParticles(ParticleTypes.SNOWFLAKE, on.x, on.y + 0.2, on.z, 4, 0.3, 0.1, 0.3, 0.02);
					}
					host.props().ice(level, this, at, strong ? 2.4f : 2f);
				}
			}
		}
		if (over()) {
			done(action.equals("claw") ? 8 : 20);
		}
	}

	private static boolean throwsAt(int tick) {
		return tick == 12 || tick == 23 || tick == 34 || tick == 45;
	}

	@Override
	double near() {
		return 5;
	}

	@Override
	double far() {
		return 12;
	}

	@Override
	protected String moveAnimation(boolean fast) {
		return fast ? "run" : "walk";
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.SNOW_GOLEM_AMBIENT;
	}

	@Override
	public float getVoicePitch() {
		return 0.6f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.SNOW_GOLEM_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.SNOW_GOLEM_DEATH;
	}
}
