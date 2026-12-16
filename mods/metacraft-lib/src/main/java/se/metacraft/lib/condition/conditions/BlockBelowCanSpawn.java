package se.metacraft.lib.condition.conditions;

import com.mojang.serialization.MapCodec;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import se.metacraft.lib.condition.METAcraftConditions;
import se.metacraft.lib.condition.METAcraftContextParameters;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public class BlockBelowCanSpawn implements LootItemCondition {

	private static final BlockBelowCanSpawn INSTANCE = new BlockBelowCanSpawn();

	public static final MapCodec<BlockBelowCanSpawn> CODEC = MapCodec.unit(INSTANCE);

	public static BlockBelowCanSpawn getInstance() {
		return INSTANCE;
	}

	private BlockBelowCanSpawn() {}

	@Override
	public MapCodec<? extends LootItemCondition> codec() {
		return METAcraftConditions.BLOCK_BELOW_CAN_SPAWN;
	}

	@Override
	public @Nullable Boolean constantValue(@NonNull ConstantConditionEvaluationContext context) {
		return null;
	}

	@Override
	public boolean test(LootContext ctx) {
		var pos = ctx.getOptional(LootContextParams.ORIGIN);
		if (pos == null) return false;
		return METAcraftContextParameters.getEntityType(ctx).map(
				entityType -> {
					BlockPos blockBelow = BlockPos.containing(pos).below();
					return ctx.getLevel().getBlockState(blockBelow).isValidSpawn(ctx.getLevel(), blockBelow, entityType);
				}
		).orElse(false);
	}

	@Override
	public void validate(ValidationContext reporter) {
		METAcraftContextParameters.validateEntityType(reporter);
	}
}
