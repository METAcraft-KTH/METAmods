package se.metacraft.lib.condition.conditions;

import com.mojang.serialization.MapCodec;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import se.metacraft.lib.condition.METAcraftConditions;
import se.metacraft.lib.condition.METAcraftContextParameters;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public class ValidateSpawnRestriction implements LootItemCondition {

	private static final ValidateSpawnRestriction INSTANCE = new ValidateSpawnRestriction();

	public static final MapCodec<ValidateSpawnRestriction> CODEC = MapCodec.unit(INSTANCE);

	public static ValidateSpawnRestriction getInstance() {
		return INSTANCE;
	}

	private ValidateSpawnRestriction() {}

	@Override
	public MapCodec<? extends LootItemCondition> codec() {
		return METAcraftConditions.SPAWN_RESTRICTION;
	}

	@Override
	public @Nullable Boolean constantValue(@NonNull ConstantConditionEvaluationContext context) {
		return null;
	}

	@Override
	public boolean test(LootContext lootContext) {
		var pos = lootContext.getOptional(LootContextParams.ORIGIN);
		if (pos == null) return false;
		return METAcraftContextParameters.getEntityType(lootContext).map(
			entityType -> SpawnPlacements.isSpawnPositionOk(
					entityType, lootContext.getLevel(),
					BlockPos.containing(pos)
			)
		).orElse(false);
	}

	@Override
	public void validate(@NonNull ValidationContext reporter) {
		METAcraftContextParameters.validateEntityType(reporter);
	}
}
