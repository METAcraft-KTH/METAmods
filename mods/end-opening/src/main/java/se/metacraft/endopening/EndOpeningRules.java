package se.metacraft.endopening;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.serialization.Codec;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRuleType;
import net.minecraft.world.level.gamerules.GameRuleTypeVisitor;
import org.jetbrains.annotations.NotNull;

public class EndOpeningRules {

	/** Whether players can teleport to the portal room with /end-opening join once the event is over. */
	public static final GameRule<@NotNull Boolean> ALLOW_JOIN = Registry.register(
			BuiltInRegistries.GAME_RULE, Identifier.fromNamespaceAndPath(EndOpening.NAMESPACE, "allow_join"),
			new GameRule<>(
					GameRuleCategory.MISC, GameRuleType.BOOL, BoolArgumentType.bool(), GameRuleTypeVisitor::visitBoolean,
					Codec.BOOL, value -> value ? 1 : 0, true, FeatureFlagSet.of()
			)
	);

	public static void init() {
	}
}
