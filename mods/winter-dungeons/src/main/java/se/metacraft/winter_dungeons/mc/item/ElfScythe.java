package se.metacraft.winter_dungeons.mc.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import se.metacraft.winter_dungeons.core.item.ToolAbility;

/** Its power: invisible and Strength II for 10 s. */
final class ElfScythe extends AbilityTool {
	ElfScythe(Properties properties) {
		super(ToolAbility.SCYTHE, Items.NETHERITE_SWORD, properties);
	}

	/** Without particles, which would give the invisible player away. */
	@Override
	void started(ServerPlayer player) {
		int ticks = ToolAbility.SCYTHE.activeTicks();
		player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, ticks, 0, false, false, true));
		player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, ticks, 1, false, false, true));
	}
}
