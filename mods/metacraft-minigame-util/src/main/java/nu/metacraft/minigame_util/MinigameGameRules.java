package nu.metacraft.minigame_util;

import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.gamerules.*;
import org.jetbrains.annotations.NotNull;
import se.metacraft.core.METAcraftCore;

public class MinigameGameRules {

	public static final GameRule<@NotNull Boolean> REPLACE_BROKEN_BLOCKS = register(
			"replace_broken_blocks", GameRuleBuilder.forBoolean(false).category(GameRuleCategory.PLAYER)
	);

	public static void init() {

	}

	private static <T> GameRule<@NotNull T> register(
			String id, GameRuleBuilder<T> gameRuleBuilder
	) {
		return Registry.register(
				BuiltInRegistries.GAME_RULE, METAcraftCore.getID(id),
				gameRuleBuilder.build()
		);
	}
}
