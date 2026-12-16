package se.metacraft.winter_dungeons.mc.castle;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import se.metacraft.winter_dungeons.mc.boss.KrampusEffects;
import se.metacraft.winter_dungeons.mc.boss.RiggedMob;
import se.metacraft.winter_dungeons.mc.minion.KrampusMinions;
import se.metacraft.winter_dungeons.mc.mob.DungeonMobs;

import java.util.Comparator;
import java.util.List;

/**
 * Gingerbread Arbalist on an ice spike before the castle (user, 2026-12-11): never moves, nothing pushes it, and it
 * shoots crossbow bolts at whoever it sees within {@link #RANGE} blocks - single shots and a big charged shot.
 * Whoever climbs up to it gets bashed with the crossbow. Only the charged shot pushes back; single shots and the bash
 * only do damage (user, 2026-12-12; the volley of three is gone too).
 */
final class CastleGingerbread extends RiggedMob {
	static final double RANGE = 50;
	private static final double HEALTH = 200;
	/** User, 2026-12-12: up from 8 (single bolt 10, charged shot 16, bash 8, before the Difficulty). */
	private static final double DAMAGE = 10;
	/** Blocks per tick (user, 2026-12-11: they missed too much). */
	private static final double BOLT_SPEED = 3.2;
	private static final double CHARGED_SPEED = 3.6;
	private static final int BOLT_TICKS = 25;
	/** How long before each shot it stops aiming. */
	private static final int AIM_BEFORE = 3;
	/** How far a bolt goes astray, per block it flies. */
	private static final double SPREAD = 0.01;
	/** Of where the target is heading: 1 = aims exactly where it will be if it keeps walking. */
	private static final double LEAD = 0.9;
	/** Single shots are played this much faster than modelled (user: it fired too slowly). */
	private static final float SHOOT_SPEED = 1.5f;
	private static final int CHARGED_AT = 47;

	private final CastleGuards guards;
	private final int firstShot;
	private Vec3 home;
	private Vec3 aim;
	/** The target's position last tick and its walk per tick, for leading the shots. */
	private ServerPlayer tracked;
	private Vec3 trackedAt;
	private Vec3 walk = Vec3.ZERO;

	/** @param firstShot ticks until it may first shoot, so that the two don't shoot at once */
	CastleGingerbread(ServerLevel level, CastleGuards guards, int firstShot) {
		super(DungeonMobs.GINGERBREAD_ARBALIST, level, "gingerbread_arbalist", 1);
		this.guards = guards;
		this.firstShot = firstShot;
		KrampusMinions.set(this, Attributes.MAX_HEALTH, HEALTH);
		KrampusMinions.set(this, Attributes.ATTACK_DAMAGE, DAMAGE);
		KrampusMinions.set(this, Attributes.KNOCKBACK_RESISTANCE, 1);
		KrampusMinions.set(this, Attributes.FOLLOW_RANGE, RANGE + 4);
		setCustomName(Component.literal("Gingerbread Arbalist"));
		setNoGravity(true);
	}

	@Override
	public void appear(ServerLevel level) {
		Vec3 ground = KrampusEffects.ground(level, position(), this);
		home = ground == null ? position() : ground;
		setPos(home);
		setHealth(getMaxHealth());
		ready("shoot", firstShot);
		ready("charged", firstShot + 110);
		super.appear(level);
	}

	@Override
	public void tick() {
		super.tick();
		// It stands on its spike: no pistons, water, explosions or crowds move it.
		if (home != null && !isRemoved() && !position().equals(home)) {
			setPos(home);
			setDeltaMovement(Vec3.ZERO);
		}
	}

	/** Players it can shoot at now. */
	private List<ServerPlayer> targets(ServerLevel level) {
		return guards.foes(level).stream().filter(p -> distanceTo(p) <= RANGE && hasLineOfSight(p)).toList();
	}

	@Override
	protected float actionSpeed() {
		return "shoot".equals(action()) ? SHOOT_SPEED : 1;
	}

	/** Follows how the target walks, smoothed: jumps and turns don't throw the aim off much. */
	private void track() {
		if (prey == null || prey != tracked) {
			tracked = prey;
			trackedAt = prey == null ? null : prey.position();
			walk = Vec3.ZERO;
			return;
		}
		Vec3 now = prey.position();
		Vec3 step = now.subtract(trackedAt);
		trackedAt = now;
		if (step.lengthSqr() > 4) {
			walk = Vec3.ZERO; // teleported
		} else {
			walk = walk.scale(0.6).add(step.multiply(1, 0.3, 1).scale(0.4));
		}
	}

	@Override
	protected void think(ServerLevel level) {
		track();
		List<ServerPlayer> foes = guards.foes(level);
		if (playAction(level, foes)) {
			return;
		}
		hold();
		prey = targets(level).stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
		if (!rested() || prey == null) {
			return;
		}
		double distance = distanceTo(prey);
		if (distance < 3 && ready("bash", 24)) {
			begin("bash", "basic_attack");
		} else if (distance > 8 && ready("charged", 170)) {
			begin("charged", "charged_shot");
			sound(level, "item.crossbow.loading_start", 1.5f, 0.7f);
		} else if (ready("shoot", 20)) {
			begin("shoot", "shoot");
		}
	}

	@Override
	protected void act(ServerLevel level, List<ServerPlayer> foes, String action, int tick) {
		hold();
		switch (action) {
			case "bash" -> {
				if (tick < 7) {
					facePrey(16);
				} else if (tick <= 10) {
					for (ServerPlayer player : foes) {
						if (inCone(player, 3.2, 75) && struck.add(player.getUUID())) {
							KrampusEffects.hurtInPlace(player, level, damageSources().mobAttack(this), damage(0.8));
						}
					}
				}
			}
			case "shoot" -> shots(level, tick, 12, 1, 1f, BOLT_SPEED, 0);
			default -> {
				// Charged shot: cranks for long, its bolt glowing; easy to see coming.
				if (tick < CHARGED_AT - AIM_BEFORE) {
					facePrey(12);
				}
				if (tick < CHARGED_AT && tick % 3 == 0) {
					Vec3 bolt = bone("bolt");
					level.sendParticles(ParticleTypes.ELECTRIC_SPARK, bolt.x, bolt.y, bolt.z, 3, 0.2, 0.2, 0.2, 0.02);
				}
				if (tick == 30) {
					sound(level, "item.crossbow.loading_end", 1.5f, 0.6f);
				}
				shots(level, tick, CHARGED_AT, 1.6, 1.7f, CHARGED_SPEED, 1.2);
			}
		}
		if (over()) {
			done(action.equals("shoot") ? 4 : 12);
		}
	}

	/** One shot that leaves at {@code at}: aims until shortly before. */
	private void shots(ServerLevel level, int tick, int at, double damage, float size, double speed, double push) {
		if (tick <= at - AIM_BEFORE) {
			facePrey(20);
		}
		if (tick == at - AIM_BEFORE && prey != null) {
			// Where it will be when the bolt gets there, if it keeps walking.
			Vec3 body = prey.position().add(0, prey.getBbHeight() * 0.55, 0);
			double flight = bone("bolt").distanceTo(body) / speed + AIM_BEFORE;
			aim = body.add(walk.scale(flight * LEAD));
		}
		if (tick == at && aim != null) {
			Vec3 from = bone("bolt");
			double off = from.distanceTo(aim) * SPREAD;
			Vec3 target = aim.add(getRandom().nextGaussian() * off, getRandom().nextGaussian() * off * 0.5,
					getRandom().nextGaussian() * off);
			sound(level, "item.crossbow.shoot", 2f, size > 1 ? 0.6f : 1f);
			if (size > 1) {
				sound(level, "entity.firework_rocket.blast", 2f, 0.6f);
			}
			guards.props().bolt(level, this, from, target, speed, BOLT_TICKS, damage(damage), size, push);
			aim = null;
		}
	}

	private float damage(double factor) {
		return (float) (getAttributeValue(Attributes.ATTACK_DAMAGE) * factor);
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
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.WOOD.hitSound().orElseThrow().value();
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.WOOD.breakSound().orElseThrow().value();
	}

	@Override
	public float getVoicePitch() {
		return 1.3f;
	}
}
