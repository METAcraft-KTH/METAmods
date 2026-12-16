package se.metacraft.lib.util.helper;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JavaOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.random.WeightedList;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.IntProviders;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.loot.predicates.AllOfCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.jetbrains.annotations.Nullable;
import se.metacraft.lib.METAcraftLib;
import se.metacraft.lib.condition.conditions.NotInWall;
import se.metacraft.lib.condition.conditions.ValidateSpawnPredicate;
import se.metacraft.lib.condition.conditions.ValidateSpawnRestriction;
import se.metacraft.lib.mixin.PrimedTntAccessor;
import se.metacraft.lib.util.EntityTarget;
import se.metacraft.lib.util.METACodecs;
import se.metacraft.lib.util.error_reporters.LoggingErrorReporter;

import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;

public class EntityHelper {

	public static Optional<Entity> loadEntityWithPassengers(ValueInput nbt, Level world, EntitySpawnReason reason, BiFunction<Entity, ValueInput, Entity> entityProcessor) {
		return loadEntityWithPassengers(nbt, world, new EntitySpawnRequest(reason, false), entityProcessor);
	}

	public static Optional<Entity> loadEntityWithPassengers(ValueInput nbt, Level world, EntitySpawnRequest reason, BiFunction<Entity, ValueInput, Entity> entityProcessor) {
		return getEntityFromNBTSafely(nbt, world, reason).map(e -> entityProcessor.apply(e, nbt)).map(entity -> {
			var passengers = nbt.childrenListOrEmpty(Entity.TAG_PASSENGERS);
			for (var p : passengers) {
				loadEntityWithPassengers(p, world, reason, entityProcessor).ifPresent(
						passenger -> passenger.startRiding(entity, true, false)
				);
			}
			return entity;
		});
	}

	public static void initializeEntity(
			Entity entity, @Nullable ValueInput nbt,
			ServerLevelAccessor world, DifficultyInstance difficulty,
			EntitySpawnReason spawnReason, @Nullable SpawnGroupData entityData
	) {
		if (entity instanceof Mob mob) {
			mob.finalizeSpawn(world, difficulty, spawnReason, entityData);
			if (nbt != null) {
				try (var logging = LoggingErrorReporter.create(() -> "metacraft:EntityHelper#initializeEntity", METAcraftLib.LOGGER)) {
					var writeView = TagValueOutput.createWithContext(logging, entity.registryAccess());
					mob.saveWithoutId(writeView);
					CompoundTag data = writeView.buildResult();
					data.merge(ViewHelper.getNBT(nbt));
					var readView = TagValueInput.create(logging, entity.registryAccess(), data);
					mob.load(readView);
				}
			}
		}
	}

	public static Optional<Entity> getEntityFromNBTSafely(ValueInput nbt, Level world, EntitySpawnReason reason) {
		return getEntityFromNBTSafely(nbt, world, new EntitySpawnRequest(reason, false));
	}

	public static Optional<Entity> getEntityFromNBTSafely(ValueInput nbt, Level world, EntitySpawnRequest reason) {
		try {
			return EntityType.create(nbt, world, reason);
		} catch (RuntimeException runtimeException) {
			METAcraftLib.LOGGER.warn("Exception loading entity: ", runtimeException);
			return Optional.empty();
		}
	}

	public static void setOwner(Entity entity, Entity owner) {
		if (entity instanceof Projectile projectile) {
			projectile.setOwner(owner);
		}
		if (entity instanceof TamableAnimal tameable && owner instanceof Player p) {
			tameable.tame(p);
		}
		if (entity instanceof Vex vex && owner instanceof Mob mob) {
			vex.setOwner(mob);
		}
		if (entity instanceof EvokerFangs evokerFangs && owner instanceof LivingEntity living) {
			evokerFangs.setOwner(living);
		}
		if (entity instanceof AreaEffectCloud cloud && owner instanceof LivingEntity living) {
			cloud.setOwner(living);
		}
		if (entity instanceof PrimedTntAccessor tnt && owner instanceof LivingEntity living) {
			tnt.setOwner(EntityReference.of(living));
		}
		if (entity instanceof EntityTarget.CanSetOwner can) {
			can.setOwner(owner);
		}
	}

	public record SpawnEntry(CompoundTag entity, boolean initialize, boolean preventDespawn, SpawnRules spawnRules, Optional<EquipmentTable> equipment) {
		public static final Codec<SpawnEntry> CODEC = RecordCodecBuilder.create(
				instance -> instance.group(
						CompoundTag.CODEC.fieldOf("entity").forGetter(SpawnEntry::entity),
						Codec.BOOL.optionalFieldOf("initialize", true).forGetter(SpawnEntry::initialize),
						Codec.BOOL.optionalFieldOf("prevent_despawn", false).forGetter(SpawnEntry::preventDespawn),
						SpawnRules.CODEC.optionalFieldOf("spawn_rules", new SpawnRules()).forGetter(SpawnEntry::spawnRules),
						EquipmentTable.CODEC.optionalFieldOf("equipment").forGetter(SpawnEntry::equipment)
				).apply(instance, SpawnEntry::new)
		);

		public static final Codec<WeightedList<SpawnEntry>> POOL_CODEC = Codec.withAlternative(
				WeightedList.nonEmptyCodec(CODEC), SpawnEntry.CODEC, WeightedList::of
		);

		public record SpawnRules(Optional<LootItemCondition> condition, EntitySpawnReason spawnReason, IntProvider horizontalRange, IntProvider verticalRange) {
			public SpawnRules() {
				this(Optional.empty(), EntitySpawnReason.MOB_SUMMONED, ConstantInt.of(0), ConstantInt.of(0));
			}
			public static final Codec<SpawnRules> CODEC = RecordCodecBuilder.create(
					instance -> instance.group(
							LootItemCondition.DIRECT_CODEC.optionalFieldOf("condition").forGetter(SpawnRules::condition),
							METACodecs.SPAWN_REASON_CODEC.optionalFieldOf("spawn_reason", EntitySpawnReason.MOB_SUMMONED).forGetter(SpawnRules::spawnReason),
							IntProviders.CODEC.optionalFieldOf("horizontal_range", ConstantInt.of(0)).forGetter(SpawnRules::horizontalRange),
							IntProviders.CODEC.optionalFieldOf("vertical_range", ConstantInt.of(0)).forGetter(SpawnRules::verticalRange)
					).apply(instance, SpawnRules::new)
			);
		}

		public static CompoundTag createNBTFromMap(Map<String, Object> map) {
			return CompoundTag.CODEC.parse(JavaOps.INSTANCE, map).resultOrPartial(METAcraftLib.LOGGER::error).orElse(new CompoundTag());
		}

		public static <T extends Entity> CompoundTag createEntityNBTFrom(EntityType<T> type) {
			return createEntityNBTFrom(type, new CompoundTag());
		}

		public static <T extends Entity> CompoundTag createEntityNBTFrom(EntityType<T> type, CompoundTag data) {
			Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
			data.putString("id", id.toString());
			return data;
		}

		public static SpawnEntry createEntry(
				CompoundTag entity, int horizontalRange, int verticalRange
		) {
			return createEntry(entity, true, false, horizontalRange, verticalRange);
		}

		public static SpawnEntry createEntry(
				CompoundTag entity, Optional<LootItemCondition> spawnCondition, EntitySpawnReason spawnReason, int horizontalRange, int verticalRange
		) {
			return new SpawnEntry(
					entity, true, false,
					new SpawnRules(
							spawnCondition, spawnReason,
							UniformInt.of(-horizontalRange, horizontalRange),
							UniformInt.of(verticalRange, verticalRange)
					),
					Optional.empty()
			);
		}

		public static SpawnEntry createEntry(
				CompoundTag entity, boolean initialize, boolean preventDespawn, int horizontalRange, int verticalRange
		) {
			return createEntry(
					entity, initialize, preventDespawn, Optional.of(AllOfCondition.allOf(
							HolderSet.direct(
									Holder.direct(NotInWall.getInstance()), Holder.direct(ValidateSpawnRestriction.getInstance()),
									Holder.direct(new ValidateSpawnPredicate(Optional.empty()))
							)
					)), EntitySpawnReason.TRIAL_SPAWNER, horizontalRange, verticalRange
			);
		}

		public static SpawnEntry createEntry(
				CompoundTag entity, boolean initialize, boolean preventDespawn,
				Optional<LootItemCondition> spawnCondition, EntitySpawnReason spawnReason, int horizontalRange, int verticalRange
		) {
			return new SpawnEntry(
					entity, initialize, preventDespawn,
					new SpawnRules(
							spawnCondition, spawnReason,
							UniformInt.of(-horizontalRange, horizontalRange),
							UniformInt.of(verticalRange, verticalRange)
					),
					Optional.empty()
			);
		}
	}

}
