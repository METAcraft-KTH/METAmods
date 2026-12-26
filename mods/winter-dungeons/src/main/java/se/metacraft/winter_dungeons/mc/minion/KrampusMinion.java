package se.metacraft.winter_dungeons.mc.minion;

import se.metacraft.winter_dungeons.core.boss.MinionKind;
import se.metacraft.winter_dungeons.mc.boss.KrampusBoss;
import se.metacraft.winter_dungeons.mc.boss.RiggedMob;
import se.metacraft.winter_dungeons.mc.mob.DungeonMobs;
import se.metacraft.winter_dungeons.mc.model.ModelHolder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * One of Krampus' minions, with him or in a maze: like him, an invisible hitbox to vanilla clients with a {@link ModelHolder} on it. It
 * hunts the nearest foe and plays one action at a time; what the actions do is up to each kind. Times are
 * animation ticks, so an empowered minion (Cursed Carol) acts faster. Never saved.
 */
public abstract class KrampusMinion extends RiggedMob {
	private static final float EMPOWERED_SPEED = 1.35f;
	private static final double EMPOWERED_DAMAGE = 1.3;
	/** Krampus can't be hurt while it lives, so it mustn't get lost: it returns to him when this far away ... */
	private static final double LOST_DISTANCE = 40;
	/** ... or after not seeing anybody for this long. */
	private static final int LOST_TICKS = 240;

	/** A resting minion ticks fully once in this many ticks. */
	private static final int RESTING_TICKS = 10;
	/** And looks for foes once in this many. */
	private static final int LOOKING_TICKS = 2;

	final MinionHost host;
	public final MinionKind kind;
	final boolean strong;
	private int empoweredUntil;
	/** When it last saw a foe. */
	private int inFightAt;

	KrampusMinion(ServerLevel level, MinionHost host, MinionKind kind, boolean strong) {
		super(DungeonMobs.minion(kind), level, kind.rig(), strong ? MinionKind.STRONG_SIZE : 1);
		this.host = host;
		this.kind = kind;
		this.strong = strong;
		KrampusMinions.set(this, Attributes.MAX_HEALTH, kind.health() * (strong ? MinionKind.STRONG_HEALTH : 1));
		KrampusMinions.set(this, Attributes.ATTACK_DAMAGE, kind.damage() * (strong ? MinionKind.STRONG_DAMAGE : 1));
		KrampusMinions.set(this, Attributes.MOVEMENT_SPEED, kind.speed());
		KrampusMinions.set(this, Attributes.FOLLOW_RANGE, 64);
		KrampusMinions.set(this, Attributes.KNOCKBACK_RESISTANCE, kind.knockbackResistance());
		KrampusMinions.set(this, Attributes.STEP_HEIGHT, 1.1);
		KrampusMinions.set(this, Attributes.SCALE, kind.hitboxScale() * size());
		setCustomName(Component.literal(strong ? "Frenzied " + kind.displayName() : kind.displayName()));
	}

	// ---- for the kinds ----

	/** Starts an action if one fits now ({@link #begin}). */
	abstract boolean tryAct(ServerLevel level, double distance);

	/** Distances it likes to keep: walks closer above {@code far}, away below {@code near}. */
	abstract double near();

	abstract double far();

	double moveSpeed() {
		return 1;
	}

	/** Hits a player; a Cursed Carol makes it harder. */
	boolean strike(ServerLevel level, ServerPlayer player, double factor) {
		return player.hurtServer(level, damageSources().mobAttack(this), damage(factor));
	}

	float damage(double factor) {
		return (float) (getAttributeValue(Attributes.ATTACK_DAMAGE) * factor * (empowered() ? EMPOWERED_DAMAGE : 1));
	}

	boolean floorAhead(ServerLevel level) {
		Vec3 next = position().add(ahead(1.2)).add(0, 1.2, 0);
		return level.clip(new ClipContext(next, next.add(0, -5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
				this)).getType() != HitResult.Type.MISS;
	}

	boolean empowered() {
		return tickCount < empoweredUntil;
	}

	void empower(int ticks) {
		empoweredUntil = tickCount + ticks;
	}

	/** Since it last saw a foe. */
	public int ticksWithoutSight() {
		return tickCount - inFightAt;
	}

	// ---- every tick ----

	@Override
	protected boolean isAbandoned(ServerLevel level) {
		return host.isGone();
	}

	/**
	 * Standing about with nobody to fight, as most of a maze's do: vanilla's physics would find it where it is. It looks for
	 * foes every other tick all the same, and whatever hits or pushes it wakes it at once; now and then it ticks anyway, e.g. if
	 * the floor went.
	 */
	@Override
	protected boolean isResting() {
		int turn = tickCount + getId();
		return turn % RESTING_TICKS != 0 && prey == null && action() == null && !isSpawning()
				&& !isDeadOrDying() && !isRemoved() && onGround() && getDeltaMovement().horizontalDistanceSqr() < 1e-6
				&& getDeltaMovement().y <= 0
				&& hurtTime == 0 && damageCooldownTime == 0 && !isOnFire() && !isInWater() && getActiveEffects().isEmpty()
				&& !host.isGone() && host.home().isEmpty()
				&& (turn % LOOKING_TICKS != 0 || host.foesOf(this, (ServerLevel) level()).isEmpty());
	}

	@Override
	protected void whileAlive(ServerLevel level) {
		if (empowered() && tickCount % 8 == 0) {
			level.sendParticles(ParticleTypes.NOTE, getX(), getY() + getBbHeight() + 0.3, getZ(), 1, 0.3, 0.1, 0.3, 1);
		}
	}

	@Override
	protected float actionSpeed() {
		return action() != null && empowered() ? EMPOWERED_SPEED : 1;
	}

	@Override
	protected void think(ServerLevel level) {
		List<ServerPlayer> foes = host.foesOf(this, level);
		if (prey == null || !foes.contains(prey) || tickCount % 40 == 0) {
			prey = foes.stream().min((a, b) -> Double.compare(distanceToSqr(a), distanceToSqr(b))).orElse(null);
		}
		if (foes.isEmpty() || foes.stream().anyMatch(this::hasLineOfSight)) {
			inFightAt = tickCount;
		}
		host.home().filter(home -> position().distanceTo(home) > LOST_DISTANCE || ticksWithoutSight() > LOST_TICKS)
				.ifPresent(home -> {
					inFightAt = tickCount;
					level.sendParticles(ParticleTypes.POOF, getX(), getY() + 1, getZ(), 15, 0.3, 0.5, 0.3, 0.05);
					teleportTo(home.x, home.y, home.z);
					done(10);
				});
		if (playAction(level, foes)) {
			return;
		}
		if (prey == null) {
			hold();
			return;
		}
		double distance = flatDistance(prey);
		if (rested() && tryAct(level, distance)) {
			return;
		}
		move(distance);
	}

	private void move(double distance) {
		if (distance > far() || !hasLineOfSight(prey)) {
			walkTo(prey, moveSpeed());
		} else if (distance < near()) {
			backAwayFrom(prey, 5, moveSpeed());
		} else {
			hold();
		}
	}

	// ---- damage ----

	@Override
	public boolean ignores(DamageSource source) {
		return super.ignores(source) || source.getEntity() instanceof KrampusMinion
				|| source.getEntity() instanceof KrampusBoss;
	}
}
