package se.metacraft.winter_dungeons.mc.item;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

/**
 * The snowball launcher's: whoever it hits is hurt and freezes as in powder snow; leather armour protects from the frost. To clients it is a
 * vanilla snowball, and so it is after a restart in mid-air.
 */
final class FrostSnowball extends Snowball {
	/** One and a half hearts (user, 2026-12-14), before armour. */
	private static final float DAMAGE = 3;
	/** Beyond fully frozen. Outside powder snow 2 of it thaw per tick, so one hit freezes for 2.5 s and then fades. */
	private static final int FROST = 100;
	private static final int MOST_FROST = 340;

	FrostSnowball(Level level, LivingEntity shooter) {
		super(level, shooter, new ItemStack(Items.SNOWBALL));
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		// Instead of vanilla's, which only hurts blazes.
		if (hit.getEntity() instanceof LivingEntity struck) {
			struck.damageCooldownTime = 0; // every snowball of a burst counts
		}
		hit.getEntity().hurt(damageSources().thrown(this, getOwner()), DAMAGE);
		if (hit.getEntity() instanceof LivingEntity target && target.canFreeze() && mayHarm(target)) {
			int frozen = Math.max(target.getTicksFrozen(), target.getTicksRequiredToFreeze()) + FROST;
			target.setTicksFrozen(Math.max(target.getTicksFrozen(), Math.min(frozen, MOST_FROST)));
		}
	}

	/** Not where PvP is off, and not between team mates without friendly fire. */
	private boolean mayHarm(LivingEntity target) {
		return !(target instanceof Player hit && getOwner() instanceof Player shooter) || shooter.canHarmPlayer(hit);
	}
}
