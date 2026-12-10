package se.metacraft.lib.condition.conditions;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.storage.loot.ValidationContext;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import se.metacraft.lib.condition.METAcraftConditions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public class SolidBlockBelow implements LootItemCondition {

	private static final SolidBlockBelow INSTANCE = new SolidBlockBelow();

	public static final MapCodec<SolidBlockBelow> CODEC = MapCodec.unit(INSTANCE);

	public static SolidBlockBelow getInstance() {
		return INSTANCE;
	}

	private SolidBlockBelow() {}

	@Override
	public MapCodec<? extends LootItemCondition> codec() {
		return METAcraftConditions.SOLID_BLOCK_BELOW;
	}

	@Override
	public @Nullable Boolean constantValue(@NonNull ConstantConditionEvaluationContext context) {
		return null;
	}

	@Override
	public boolean test(LootContext lootContext) {
		var origin = lootContext.getOptional(LootContextParams.ORIGIN);
		if (origin == null) return false;
		var pos = BlockPos.containing(origin).below();
		return !lootContext.getLevel().getBlockState(pos).getCollisionShape(lootContext.getLevel(), pos).isEmpty();
	}

	@Override public void validate(@NonNull ValidationContext context) {

	}
}
