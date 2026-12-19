package se.metacraft.season_5;

import eu.pb4.polymer.rsm.api.RegistrySyncUtils;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.gamerules.*;
import se.metacraft.core.METAcraftCore;
import org.jetbrains.annotations.NotNull;

public class S5GameRules {

	public static final GameRule<@NotNull Boolean> END_VOID_OVERWORLD_TELEPORT = register(
			"end_void_overworld_teleport", GameRuleBuilder.forBoolean(false).category(GameRuleCategory.PLAYER)
	);


	public static void init() {

	}

	private static <T> GameRule<@NotNull T> register(
			String id, GameRuleBuilder<T> gameRuleBuilder
	) {
		var rule = Registry.register(
				BuiltInRegistries.GAME_RULE, METAcraftCore.getID(id),
				gameRuleBuilder.build()
		);
		RegistrySyncUtils.setServerEntry(BuiltInRegistries.GAME_RULE, rule);
		return rule;
	}

}
