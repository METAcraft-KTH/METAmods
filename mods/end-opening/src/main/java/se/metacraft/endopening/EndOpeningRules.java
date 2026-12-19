package se.metacraft.endopening;

import eu.pb4.polymer.rsm.api.RegistrySyncUtils;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import org.jetbrains.annotations.NotNull;

public class EndOpeningRules {

	/** Whether players can teleport to the portal room with /end-opening join once the event is over. */
	public static final GameRule<@NotNull Boolean> ALLOW_JOIN = Registry.register(
			BuiltInRegistries.GAME_RULE, Identifier.fromNamespaceAndPath(EndOpening.NAMESPACE, "allow_join"),
			GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).build()
	);

	public static void init() {
		RegistrySyncUtils.setServerEntry(BuiltInRegistries.GAME_RULE, ALLOW_JOIN);
	}
}
