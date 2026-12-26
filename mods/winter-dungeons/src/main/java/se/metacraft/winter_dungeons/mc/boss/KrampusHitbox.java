package se.metacraft.winter_dungeons.mc.boss;

import de.tomalbrc.bil.api.AnimatedEntity;
import de.tomalbrc.bil.api.AnimatedEntityHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import se.metacraft.winter_dungeons.mc.minion.KrampusMinions;
import se.metacraft.winter_dungeons.mc.mob.DungeonMobs;
import se.metacraft.winter_dungeons.mc.mob.HitStandIn;

/**
 * Where players can hit Krampus: invisible ({@link HitStandIn}), as wide as his model, following
 * him and passing melee hits on. His own body stays narrower, for walking and walls. Not a vanilla interaction
 * entity: aiming at one of those keeps clients from raising a shield or eating. Never saved.
 */
final class KrampusHitbox extends Monster implements AnimatedEntity {
	/** 2.2 blocks wide, arms and shoulders included. The part above his head is out of the way. */
	static final double SCALE = 3.67;

	private final KrampusBoss boss;

	KrampusHitbox(ServerLevel level, KrampusBoss boss) {
		super(DungeonMobs.KRAMPUS_HITBOX, level);
		this.boss = boss;
		KrampusMinions.set(this, Attributes.SCALE, SCALE);
		KrampusMinions.set(this, Attributes.KNOCKBACK_RESISTANCE, 1);
		setNoAi(true);
		setNoGravity(true);
		setSilent(true);
		noPhysics = true;
		xpReward = 0;
		refreshDimensions(); // vanilla does it in tick()
		snapTo(boss.getX(), boss.getY(), boss.getZ(), 0f, 0f);
	}

	/** It has no model of its own: what a hit on it shows (critical hits) belongs on his. */
	@Override
	public AnimatedEntityHolder getHolder() {
		return boss == null ? null : boss.getHolder(); // asked for while it is being made
	}

	@Override
	public float getShadowRadius() {
		return 0;
	}

	/** Only follows him: no AI, no physics, no surroundings. */
	@Override
	public void tick() {
		if (boss.isRemoved() || boss.level() != level()) {
			discard();
		} else {
			setPos(boss.position());
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		// Anything else (explosions, ...) reaches Krampus himself.
		return source.getDirectEntity() instanceof ServerPlayer && boss.hurtServer(level, source, amount);
	}

	/** {@code /kill @e} and the like: it goes with him. */
	@Override
	public void kill(ServerLevel level) {
	}

	@Override
	public void checkDespawn() {
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean canBeHitByProjectile() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public void igniteForTicks(int ticks) {
	}

	@Override
	public boolean canBeAffected(MobEffectInstance effect) {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	public boolean startRiding(Entity vehicle, boolean force, boolean sendEvent) {
		return false;
	}

	@Override
	protected Component getTypeName() {
		return Component.literal(KrampusBoss.NAME);
	}
}
