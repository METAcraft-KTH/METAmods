package se.metacraft.winter_dungeons.mc.bridge;

import se.metacraft.winter_dungeons.core.bridge.BridgeConfig;
import se.metacraft.winter_dungeons.core.bridge.BridgeThrow;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.mc.boss.KrampusEffects;
import se.metacraft.winter_dungeons.mc.boss.RiggedMob;
import se.metacraft.winter_dungeons.mc.minion.KrampusMinions;
import se.metacraft.winter_dungeons.mc.mob.DungeonMobs;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import se.metacraft.winter_dungeons.mc.util.Look;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Evil Snowman of the Bridge (Room 2): stays at its point and throws barrages of four flat snowballs that knock
 * players back; claws whoever comes close. Nothing to do with Krampus.
 */
final class BridgeSnowman extends RiggedMob {
	private final Bridge bridge;
	private final BridgeConfig config;
	private final int barrageTicks;
	private final int firstBarrage;
	private Vec3 home;

	/**
	 * @param barrageTicks from one barrage to the next
	 * @param firstBarrage ticks until the first one, so that the three don't throw at once
	 */
	BridgeSnowman(ServerLevel level, Bridge bridge, int barrageTicks, int firstBarrage) {
		super(DungeonMobs.BRIDGE_SNOWMAN, level, "evil_snowman", 1);
		this.bridge = bridge;
		this.config = bridge.config();
		this.barrageTicks = barrageTicks;
		this.firstBarrage = firstBarrage;
		KrampusMinions.set(this, Attributes.MAX_HEALTH, config.health());
		KrampusMinions.set(this, Attributes.ATTACK_DAMAGE, config.damage());
		KrampusMinions.set(this, Attributes.KNOCKBACK_RESISTANCE, 1);
		KrampusMinions.set(this, Attributes.SCALE, config.hitboxScale());
		setCustomName(Look.of(bridge.run().dungeonName()).value("Evil Snowman"));
		setNoGravity(true);
	}

	@Override
	public void appear(ServerLevel level) {
		Vec3 ground = KrampusEffects.ground(level, position(), this);
		home = ground == null ? position() : ground;
		setPos(home);
		ready("barrage", firstBarrage);
		super.appear(level);
	}

	@Override
	public void tick() {
		super.tick();
		// Nothing moves it: no pistons, water, explosions or crowds.
		if (home != null && !isRemoved() && !position().equals(home)) {
			setPos(home);
			setDeltaMovement(Vec3.ZERO);
		}
	}

	@Override
	protected void think(ServerLevel level) {
		List<ServerPlayer> foes = bridge.foes(level);
		if (playAction(level, foes)) {
			return;
		}
		hold();
		prey = nearest(foes).orElse(null);
		if (!rested() || prey == null) {
			return;
		}
		if (flatDistance(prey) < config.clawFrom() && hasLineOfSight(prey) && ready("claw", 24)) {
			begin("claw", "basic_attack");
			return;
		}
		Optional<ServerPlayer> target = target(foes);
		if (target.isPresent() && ready("barrage", barrageTicks)) {
			prey = target.get();
			begin("barrage", "snowball_barrage");
			sound(SoundMoment.SNOWMAN_BARRAGE);
		}
	}

	private Optional<ServerPlayer> nearest(List<ServerPlayer> foes) {
		return foes.stream().filter(this::reaches).min(Comparator.comparingDouble(this::distanceToSqr));
	}

	private boolean reaches(ServerPlayer player) {
		return distanceTo(player) <= config.reach();
	}

	private boolean canThrowAt(ServerPlayer player) {
		return reaches(player) && hasLineOfSight(player);
	}

	/** Anyone it can throw at, so that not always the first in line gets everything. */
	private Optional<ServerPlayer> target(List<ServerPlayer> foes) {
		List<ServerPlayer> targets = foes.stream().filter(this::canThrowAt).toList();
		return targets.isEmpty() ? Optional.empty() : Optional.of(targets.get(getRandom().nextInt(targets.size())));
	}

	@Override
	protected void act(ServerLevel level, List<ServerPlayer> foes, String action, int tick) {
		hold();
		if (action.equals("claw")) {
			if (tick < 8) {
				facePrey(16);
			} else if (tick <= 10) {
				claw(level, foes);
			}
		} else {
			facePrey(16);
			if (tick == 12 || tick == 23 || tick == 34 || tick == 45) {
				if (prey == null || !foes.contains(prey) || !canThrowAt(prey)) {
					prey = target(foes).orElse(null);
				}
				if (prey != null) {
					throwAt(level, prey);
				}
			}
		}
		if (over()) {
			done(8);
		}
	}

	private void claw(ServerLevel level, List<ServerPlayer> foes) {
		for (ServerPlayer player : foes) {
			if (inCone(player, config.clawReach(), 75) && struck.add(player.getUUID())
					&& player.hurtServer(level, damageSources().mobAttack(this), damage(config.clawDamage()))) {
				knockBack(player, player.position().subtract(position()));
				sound(SoundMoment.SNOWMAN_CLAW);
			}
		}
	}

	private void throwAt(ServerLevel level, ServerPlayer target) {
		Vec3 hand = bone("snowball");
		Vec3 way = target.position().add(0, config.aimHeight(), 0).subtract(hand);
		BridgeThrow thrown = BridgeThrow.at(config, way.x, way.y, way.z, bridge.walk(target), getRandom().nextGaussian());
		sound(SoundMoment.SNOWMAN_THROW);
		bridge.props().bridgeSnowball(level, config, this, hand, thrown, damage(1), size(), this::knockBack);
	}

	private float damage(double factor) {
		return (float) (getAttributeValue(Attributes.ATTACK_DAMAGE) * factor);
	}

	private void sound(SoundMoment moment) {
		if (level() instanceof ServerLevel level) {
			Sounds.playAt(level, getX(), getY(), getZ(), bridge.run(), moment);
		}
	}

	/** Always the same: sets the speed outright, so no armour or attribute changes it. Not for somebody this hit made fall. */
	private void knockBack(ServerPlayer player, Vec3 direction) {
		if (!player.isSpectator()) {
			KrampusEffects.throwBack(player, player.position().subtract(direction), config.knockback(), config.knockbackUp());
		}
	}

	/** Projectiles bounce off until somebody has reached the far side. */
	@Override
	protected float lets(ServerLevel level, DamageSource source) {
		boolean projectile = source.is(DamageTypeTags.IS_PROJECTILE) || source.getDirectEntity() instanceof Projectile;
		if (!projectile || bridge.projectilesHurt()) {
			return 1;
		}
		Vec3 from = source.getSourcePosition();
		Vec3 at = from == null ? getEyePosition() : getBoundingBox().getCenter()
				.add(from.subtract(getBoundingBox().getCenter()).normalize().scale(0.8));
		// Also for an archer at the other end of the bridge, who is beyond the usual 32 blocks.
		level.sendParticles(ParticleTypes.ENCHANTED_HIT, true, true, at.x, at.y, at.z, 12, 0.2, 0.2, 0.2, 0.3);
		level.sendParticles(ParticleTypes.CRIT, true, true, at.x, at.y, at.z, 6, 0.2, 0.2, 0.2, 0.3);
		sound(SoundMoment.SNOWMAN_IMMUNE);
		return 0;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean isPushedByFluid() {
		return false;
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
