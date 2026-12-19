package se.metacraft.winter_dungeons.mc.castle;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import se.metacraft.winter_dungeons.mc.boss.KrampusEffects;
import se.metacraft.winter_dungeons.mc.boss.RiggedMob;
import se.metacraft.winter_dungeons.mc.minion.KrampusMinions;
import se.metacraft.winter_dungeons.mc.mob.DungeonMobs;

import java.util.Comparator;
import java.util.List;

/**
 * Frost Golem before the castle gate (user, 2026-12-11): slow and tanky, nothing pushes it. Guards its spot and
 * doesn't follow anybody far from it. Punch close up, Ground Pound (a shockwave that throws everybody near up and
 * away and slows them), Snowball Throw (a big snowball from afar). Below half health it is Enraged: it acts faster,
 * a Ground Pound leaves ice behind and it throws three snowballs at once. Its death opens the castle's fences.
 */
final class CastleGolem extends RiggedMob {
	private static final double HEALTH = 160;
	private static final double ARMOR = 8;
	private static final double DAMAGE = 9;
	private static final double SPEED = 0.24;
	/** How far from its spot it chases anybody; then it goes back. */
	private static final double LEASH = 12;
	private static final double POUND_REACH = 6;
	private static final float ENRAGED_SPEED = 1.3f;

	private final CastleGuards guards;
	private Vec3 home;
	private boolean enraged;
	private Vec3 aim;

	CastleGolem(ServerLevel level, CastleGuards guards) {
		super(DungeonMobs.FROST_GOLEM, level, "frost_golem", 1);
		this.guards = guards;
		KrampusMinions.set(this, Attributes.MAX_HEALTH, HEALTH);
		KrampusMinions.set(this, Attributes.ARMOR, ARMOR);
		KrampusMinions.set(this, Attributes.ATTACK_DAMAGE, DAMAGE);
		KrampusMinions.set(this, Attributes.MOVEMENT_SPEED, SPEED);
		KrampusMinions.set(this, Attributes.KNOCKBACK_RESISTANCE, 1);
		KrampusMinions.set(this, Attributes.FOLLOW_RANGE, 40);
		KrampusMinions.set(this, Attributes.STEP_HEIGHT, 1.1);
		setCustomName(Component.literal("Frost Golem"));
	}

	@Override
	public void appear(ServerLevel level) {
		home = position();
		setHealth(getMaxHealth());
		ready("throw", 40);
		super.appear(level);
	}

	@Override
	protected void think(ServerLevel level) {
		List<ServerPlayer> foes = guards.foes(level);
		if (!enraged && getHealth() < getMaxHealth() / 2) {
			enraged = true;
			sound(level, "entity.ravager.roar", 2f, 0.7f);
			level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 1.5, getZ(), 60, 1, 1, 1, 0.15);
		}
		if (playAction(level, foes)) {
			return;
		}
		// Only those near its post count; it never wanders off after anybody.
		prey = foes.stream().filter(p -> p.position().distanceTo(home) < LEASH + 14 && hasLineOfSight(p))
				.min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
		if (prey == null) {
			goHome();
			return;
		}
		double distance = flatDistance(prey);
		if (rested() && act(level, distance, foes)) {
			return;
		}
		boolean preyNearPost = prey.position().distanceTo(home) < LEASH;
		if (distance > 2.2 && preyNearPost) {
			if (tickCount % 8 == 0 || getNavigation().isDone()) {
				getNavigation().moveTo(prey, 1);
			}
		} else if (!preyNearPost) {
			goHome();
		} else {
			hold();
		}
	}

	private void goHome() {
		if (position().distanceTo(home) > 1.5) {
			if (tickCount % 10 == 0 || getNavigation().isDone()) {
				getNavigation().moveTo(home.x, home.y, home.z, 1);
			}
		} else {
			hold();
		}
	}

	/** Starts an attack if one fits now. */
	private boolean act(ServerLevel level, double distance, List<ServerPlayer> foes) {
		long near = foes.stream().filter(p -> distanceTo(p) < POUND_REACH).count();
		if (near > 0 && (near > 1 || distance > 2.5 || enraged) && ready("pound", enraged ? 110 : 160)) {
			begin("pound", "ground_pound");
			sound(level, "entity.iron_golem.attack", 1.5f, 0.6f);
		} else if (distance < 3.2 && ready("punch", 22)) {
			begin("punch", "basic_attack");
		} else if (distance > 5 && distance < 28 && ready("throw", enraged ? 70 : 100)) {
			begin("throw", "snowball_throw");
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
			case "punch" -> {
				if (tick < 7) {
					facePrey(20);
				} else if (tick <= 9) {
					for (ServerPlayer player : foes) {
						if (inCone(player, 3.5, 70) && struck.add(player.getUUID())
								&& player.hurtServer(level, damageSources().mobAttack(this), damage(1))) {
							KrampusEffects.throwBack(player, position(), 0.7, 0.35);
							sound(level, "entity.player.attack.strong", 1.2f, 0.6f);
						}
					}
				}
			}
			case "pound" -> {
				if (tick < 12) {
					facePrey(12);
				}
				if (tick == 16) {
					pound(level, foes);
				}
			}
			default -> {
				if (tick < 24) {
					facePrey(14);
				}
				if (tick == 24 && prey != null) {
					aim = prey.position().add(0, 0.9, 0);
				}
				if (tick == 29 && aim != null) {
					Vec3 hand = bone("snowball");
					sound(level, "entity.snow_golem.shoot", 1.5f, 0.5f);
					guards.props().snowball(level, this, hand, aim, damage(0.9), 1.4f);
					if (enraged) {
						Vec3 way = aim.subtract(hand);
						Vec3 side = new Vec3(-way.z, 0, way.x).normalize().scale(Math.max(2, way.length() * 0.15));
						guards.props().snowball(level, this, hand, aim.add(side), damage(0.7), 1.2f);
						guards.props().snowball(level, this, hand, aim.subtract(side), damage(0.7), 1.2f);
					}
					aim = null;
				}
			}
		}
		if (over()) {
			done(action.equals("punch") ? 10 : 25);
		}
	}

	/** The shockwave: the closer, the harder. */
	private void pound(ServerLevel level, List<ServerPlayer> foes) {
		sound(level, "item.mace.smash_ground_heavy", 2f, 0.6f);
		sound(level, "entity.generic.explode", 1f, 1.4f);
		for (double radius = 1; radius <= POUND_REACH; radius += 1) {
			KrampusEffects.circle(level, ParticleTypes.SNOWFLAKE, position(), radius, 2);
		}
		level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.3, getZ(), 30, 2, 0.2, 2, 0.1);
		for (ServerPlayer player : foes) {
			double distance = distanceTo(player);
			if (distance >= POUND_REACH || Math.abs(player.getY() - getY()) > 3) {
				continue;
			}
			double near = 1 - distance / POUND_REACH;
			if (player.hurtServer(level, damageSources().mobAttack(this), damage(0.6 + 0.6 * near))) {
				KrampusEffects.throwBack(player, position(), 0.5 + 0.6 * near, 0.45 + 0.2 * near);
				player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1), this);
				if (player.canFreeze()) {
					player.setTicksFrozen(Math.max(player.getTicksFrozen(), 160));
				}
			}
		}
		if (enraged) {
			guards.props().ice(level, this, position(), 2.6f);
		}
	}

	private float damage(double factor) {
		return (float) (getAttributeValue(Attributes.ATTACK_DAMAGE) * factor);
	}

	@Override
	protected float actionSpeed() {
		return enraged && action() != null ? ENRAGED_SPEED : 1;
	}

	@Override
	protected String moveAnimation(boolean fast) {
		return fast ? "run" : "walk";
	}

	@Override
	protected boolean isAbandoned(ServerLevel level) {
		return guards.isGone();
	}

	@Override
	public boolean ignores(DamageSource source) {
		return super.ignores(source) || CastleGuards.isGuard(source.getEntity());
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.SNOW_GOLEM_AMBIENT;
	}

	@Override
	public float getVoicePitch() {
		return 0.5f;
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
