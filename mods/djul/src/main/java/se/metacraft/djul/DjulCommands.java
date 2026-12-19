package se.metacraft.djul;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/** Registers {@code /djul <day> <flag>} and {@code /djul-reload}. */
public final class DjulCommands {

	private DjulCommands() {}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> register(dispatcher));
	}

	static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("djul")
				.then(Commands.argument("day", IntegerArgumentType.integer())
						.then(Commands.argument("flag", StringArgumentType.greedyString())
								.executes(ctx -> redeem(
										ctx.getSource(),
										IntegerArgumentType.getInteger(ctx, "day"),
										StringArgumentType.getString(ctx, "flag")
								)))));

		dispatcher.register(Commands.literal("djul-reload")
				.requires(PermissionPredicates.require(Djul.id("reload"), PermissionLevel.GAMEMASTERS))
				.executes(ctx -> reload(ctx.getSource())));
	}

	private static int redeem(CommandSourceStack source, int day, String rawFlag) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();

		Optional<DjulConfig.DayEntry> maybeDay = Djul.getConfig().getDay(day);
		if (maybeDay.isEmpty()) {
			source.sendFailure(Component.literal("Day " + day + " is not available."));
			return 0;
		}

		DjulClaims claims = Djul.getClaims();
		if (claims == null) {
			source.sendFailure(Component.literal("Claims storage is not ready. Please contact an admin."));
			return 0;
		}

		if (claims.hasClaimed(player.getUUID(), day)) {
			source.sendFailure(Component.literal("You have already claimed day " + day + "."));
			return 0;
		}

		DjulConfig.DayEntry entry = maybeDay.get();
		if (!FlagHasher.matches(rawFlag.trim(), entry.hash())) {
			source.sendFailure(Component.literal("Incorrect flag."));
			return 0;
		}

		List<ItemStack> rewardStacks;
		try {
			rewardStacks = entry.createStacks(source.registryAccess());
		} catch (DjulConfig.ConfigException e) {
			Djul.LOGGER.error("Failed to build rewards for day {}: {}", day, e.getMessage());
			source.sendFailure(Component.literal("Could not grant rewards for day " + day + ". Please contact an admin."));
			return 0;
		}

		if (!InventoryHelper.canFitAll(player.getInventory(), rewardStacks)) {
			source.sendFailure(Component.literal("Your inventory is too full to claim day " + day + ". Make some room and try again."));
			return 0;
		}

		try {
			claims.markClaimed(player.getUUID(), day);
		} catch (IOException e) {
			Djul.LOGGER.error("Failed to save claim for {} day {}: {}", player.getUUID(), day, e.getMessage());
			source.sendFailure(Component.literal("Failed to record your claim. Please contact an admin."));
			return 0;
		}

		InventoryHelper.giveAll(player, rewardStacks);
		source.sendSuccess(() -> Component.literal("Claimed rewards for day " + day + "!"), false);
		return 1;
	}

	private static int reload(CommandSourceStack source) {
		try {
			DjulConfig loaded = Djul.reload(source.getServer());
			int count = loaded.days().size();
			source.sendSuccess(() -> Component.literal(
					"Reloaded djul config (" + count + (count == 1 ? " day" : " days") + ")."
			), true);
			return 1;
		} catch (IOException | DjulConfig.ConfigException e) {
			Djul.LOGGER.error("Failed to reload djul config: {}", e.getMessage());
			source.sendFailure(Component.literal("Failed to reload djul config: " + e.getMessage()));
			return 0;
		}
	}
}
