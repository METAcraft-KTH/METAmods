package se.metacraft.bosses.extensions;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.phys.Vec3;

public interface OminousItemSpawnerExtension {

	default Entity metacraft_bosses$getSpawnOverride() {
		return null;
	}

	default Optional<Vec3> metacraft_bosses$getDirection(Projectile projectile, List<DispenseBehavior> settings) {
		return Optional.empty();
	}
}
