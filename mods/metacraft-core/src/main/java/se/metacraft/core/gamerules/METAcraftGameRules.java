package se.metacraft.core.gamerules;

import eu.pb4.polymer.rsm.api.RegistrySyncUtils;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.gamerules.*;
import se.metacraft.core.METAcraftCore;
import org.jetbrains.annotations.NotNull;

public class METAcraftGameRules {

	public static final GameRule<@NotNull Boolean> ARMOR_DAMAGE = register(
			"armor_damage", GameRuleBuilder.forBoolean(true).category(GameRuleCategory.PLAYER)
	);

	public static final GameRule<@NotNull Boolean> FIREWORK_BOOSTING = register(
			"firework_boosting", GameRuleBuilder.forBoolean(true).category(GameRuleCategory.PLAYER)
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
