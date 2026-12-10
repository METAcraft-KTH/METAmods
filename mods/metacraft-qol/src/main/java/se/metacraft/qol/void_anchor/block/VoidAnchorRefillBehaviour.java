package se.metacraft.qol.void_anchor.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import org.jspecify.annotations.NonNull;

/** A dispenser holding the fuel item tops up the void anchor in front of it, as one with glowstone does a respawn anchor. */
public class VoidAnchorRefillBehaviour implements DispenseBehavior {

	private static final VoidAnchorRefillBehaviour INSTANCE = new VoidAnchorRefillBehaviour();

	public static VoidAnchorRefillBehaviour getInstance() {
		return INSTANCE;
	}

	public static final MapCodec<VoidAnchorRefillBehaviour> CODEC = MapCodec.unit(INSTANCE);

	private VoidAnchorRefillBehaviour() {}

	@Override
	public @NonNull DispenseResult execute(BlockSource source, @NonNull ItemStack stack) {
		var level = source.level();
		var pos = source.pos().relative(source.state().getValue(DispenserBlock.FACING));
		var state = level.getBlockState(pos);
		if (state.getBlock() instanceof VoidAnchorBlock && VoidAnchorBlock.canCharge(state)) {
			RespawnAnchorBlock.charge(null, level, pos, state);
			stack.shrink(1);
			return DispenseResult.success(stack);
		}
		return DispenseResult.failure();
	}

	@Override
	public @NonNull MapCodec<? extends DispenseBehavior> codec() {
		return CODEC;
	}

}
