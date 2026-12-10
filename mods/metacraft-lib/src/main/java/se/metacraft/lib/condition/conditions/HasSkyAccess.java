package se.metacraft.lib.condition.conditions;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.storage.loot.ValidationContext;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import se.metacraft.lib.condition.METAcraftConditions;

import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public class HasSkyAccess implements LootItemCondition {

	public static final MapCodec<HasSkyAccess> CODEC = RecordCodecBuilder.mapCodec(
			instance -> instance.group(
					Heightmap.Types.CODEC.fieldOf("heightmap").forGetter(type -> type.heightmap)
			).apply(instance, HasSkyAccess::new)
	);

	private final Heightmap.Types heightmap;

	public HasSkyAccess(Heightmap.Types heightmap) {
		this.heightmap = heightmap;
	}

	@Override
	public MapCodec<? extends LootItemCondition> codec() {
		return METAcraftConditions.HAS_SKY_ACCESS;
	}

	@Override
	public @Nullable Boolean constantValue(ConstantConditionEvaluationContext context) {
		return null;
	}

	@Override
	public boolean test(LootContext context) {
		var pos = context.getOptional(LootContextParams.ORIGIN);
		if (pos == null) return false;
		return context.getLevel().getHeight(heightmap, Mth.floor(pos.x()), Mth.floor(pos.z())) <= pos.y();
	}

	@Override
	public void validate(@NonNull ValidationContext context) {

	}
}
