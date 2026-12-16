package se.metacraft.core.util.helper;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import se.metacraft.core.condition.METAcraftContexTypes;
import se.metacraft.lib.METAcraftLib;
import se.metacraft.lib.condition.METAcraftContextParameters;
import se.metacraft.lib.util.EntityTarget;
import se.metacraft.lib.util.error_reporters.LoggingErrorReporter;
import se.metacraft.lib.util.helper.EntityHelper;
import se.metacraft.lib.util.helper.ViewHelper;

import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

public class CoreEntityHelper {

	public static Optional<Entity> spawnEntity(
		EntityHelper.SpawnEntry data, Predicate<EntityType<?>> canSpawnCheck1,
		Predicate<Entity> canSpawnCheck2, Vec3 around, ServerLevel world, RandomSource random,
		@Nullable Entity owner
	) {
		return spawnEntity(data, canSpawnCheck1, canSpawnCheck2, around, world, random, owner, e -> Optional.empty());
	}

	public static Vec3 findPos(
		ServerLevel world, RandomSource random, EntityType<?> type, EntityHelper.SpawnEntry.SpawnRules spawnRules, Vec3 around
	) {
		double x = around.x() + spawnRules.horizontalRange().sample(random);
		double preliminaryY = around.y() + spawnRules.verticalRange().sample(random);
		double z = around.z() + spawnRules.horizontalRange().sample(random);
		int maxYRange = (int) Math.round(new Vec3(x, preliminaryY, z).distanceTo(around));
		double y = findY(world, random, type, spawnRules, x, preliminaryY, z, maxYRange);
		return new Vec3(x, y, z);
	}

	public static Optional<Entity> spawnEntity(
		EntityHelper.SpawnEntry data,
		Predicate<EntityType<?>> canSpawnCheck1, Predicate<Entity> canSpawnCheck2,
		Vec3 around, ServerLevel world, RandomSource random,
		@Nullable Entity owner, Function<Entity, Optional<Entity>> getTarget
	) {
		try (var logging = LoggingErrorReporter.create(() -> "metacraft:EntityHelper#spawnEntity", METAcraftLib.LOGGER)) {
			var view = TagValueInput.create(logging, world.registryAccess(), data.entity());
			return EntityType.by(view).flatMap(type -> {
				if (!canSpawnCheck1.test(type)) return Optional.empty();
				var pos = findPos(world, random, type, data.spawnRules(), around);
				if (canSpawn(world, random, type, data.spawnRules().condition(), data.spawnRules().spawnReason(), pos.x(), pos.y(), pos.z())) {
					return EntityHelper.loadEntityWithPassengers(view, world, data.spawnRules().spawnReason(), (e, nbt) -> {
						if (owner != null) {
							EntityHelper.setOwner(e, owner);
						}
						if (e instanceof Mob mob) {
							if (data.initialize()) {
								EntityHelper.initializeEntity(
									mob, ViewHelper.getSize(nbt) > 1 ? nbt : null,
									world, world.getCurrentDifficultyAt(mob.blockPosition()),
									data.spawnRules().spawnReason(), null
								);
							}
							if (data.preventDespawn()) {
								mob.setPersistenceRequired();
							}
							data.equipment().ifPresent(mob::equip);
						}
						e.snapTo(pos.x(), pos.y(), pos.z(), random.nextFloat() * 360.0f, 0.0f);
						getTarget.apply(e).ifPresent(target -> {
							if (e instanceof Mob mob && target instanceof LivingEntity livingTarget) {
								mob.setTarget(livingTarget);
							} else if (e instanceof EntityTarget.CanSetTarget entity) {
								entity.setTarget(target);
							}
						});
						if (owner != null) {
							var team = owner.getTeam();
							if (team != null) {
								team.getScoreboard().addPlayerToTeam(e.getScoreboardName(), team);
							}
						}
						return e;
					}).map(entity -> {
						if (!canSpawnCheck2.test(entity)) return null;
						world.tryAddFreshEntityWithPassengers(entity);
						return entity;
					});
				}
				return Optional.empty();
			});
		}
	}



	private static double findY(
		ServerLevel world, RandomSource random, EntityType<?> type, EntityHelper.SpawnEntry.SpawnRules spawnRules,
		double x, double y, double z, int maxYOffset
	) {
		int maxY = Math.min(world.getMaxY(), (int) Math.round(y) + maxYOffset);
		int minY = Math.max(world.getMinY(), (int) Math.round(y) - maxYOffset);
		int yDown = (int) Math.round(y);
		int yUp = (int) Math.round(y);
		if (canSpawn(world, random, type, spawnRules.condition(), spawnRules.spawnReason(), x, y, z)) {
			return y;
		}
		while (yDown > minY && yUp < maxY) {
			if (canSpawn(world, random, type, spawnRules.condition(), spawnRules.spawnReason(), x, yUp, z)) {
				return yUp;
			}
			if (canSpawn(world, random, type, spawnRules.condition(), spawnRules.spawnReason(), x, yDown, z)) {
				return yDown;
			}
			yDown--;
			yUp++;
		}
		return y;
	}

	public static boolean canSpawn(
		ServerLevel world, RandomSource random, EntityType<?> type, Optional<LootItemCondition> condition,
		EntitySpawnReason spawnReason, double x, double y, double z
	) {
		return condition.map(c -> canSpawn(world, random, type, c, spawnReason, x, y, z)).orElse(true);
	}

	public static boolean canSpawn(
		ServerLevel world, RandomSource random, EntityType<?> type, LootItemCondition condition,
		EntitySpawnReason spawnReason, double x, double y, double z
	) {
		LootParams lootContextParameterSet = new LootParams.Builder(world).withParameter(
			LootContextParams.ORIGIN, new Vec3(x, y, z)
		).withParameter(
			METAcraftContextParameters.ENTITY_TYPE, type
		).withParameter(
			METAcraftContextParameters.BOUNDING_BOX, type.getSpawnAABB(x, y, z)
		).withParameter(
			METAcraftContextParameters.SPAWN_REASON, spawnReason
		).create(METAcraftContexTypes.SPAWN_ENTITY);

		return condition.test(
			new LootContext.Builder(lootContextParameterSet).withOptionalRandomSource(random).create(Optional.empty())
		);
	}

}
