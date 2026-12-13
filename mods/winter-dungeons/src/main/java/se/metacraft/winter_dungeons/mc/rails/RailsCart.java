package se.metacraft.winter_dungeons.mc.rails;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.MinecartFurnace;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;

/**
 * What players see of the cart of Room 1: a furnace minecart that only goes where {@link Rails} puts it. It can't be
 * ridden, pushed, fuelled or broken.
 */
final class RailsCart extends MinecartFurnace {
	/** How high a minecart sits on its rail. */
	private static final double ON_RAIL = 0.0625;

	private final Rails rails;

	RailsCart(ServerLevel level, Rails rails) {
		super(EntityTypes.FURNACE_MINECART, level);
		this.rails = rails;
		setPermanentlyInvulnerable(true);
		setNoGravity(true);
		setCustomNameVisible(true);
	}

	/** @param y of the rail */
	void put(double x, double y, double z, float yaw, boolean smoking) {
		setPos(x, y + ON_RAIL, z);
		setYRot(yaw);
		setDeltaMovement(Vec3.ZERO);
		setHasFuel(smoking);
	}

	@Override
	public void tick() {
		// Moved by Rails alone.
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 at) {
		return player instanceof ServerPlayer user ? rails.useCart(user) : InteractionResult.PASS;
	}

	@Override
	public boolean addFuel(Vec3 from, ItemStack stack) {
		return false;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean skipAttackInteraction(Entity attacker) {
		return true;
	}

	@Override
	public boolean ignoreExplosion(Explosion explosion) {
		return true;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public void push(Entity other) {
	}

	@Override
	public void push(double x, double y, double z) {
	}

	@Override
	public PushReaction getPistonPushReaction() {
		return PushReaction.IGNORE_ENTITY;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassengers) {
		return false;
	}

	@Override
	public boolean canBeHitByProjectile() {
		return false;
	}
}
