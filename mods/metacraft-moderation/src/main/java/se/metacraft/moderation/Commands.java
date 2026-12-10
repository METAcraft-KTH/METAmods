package se.metacraft.moderation;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.suggestion.Suggestions;
import net.fabricmc.fabric.api.permission.v1.PermissionContext;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import se.metacraft.lib.METAcraftLib;
import se.metacraft.moderation.moderator_mode.ModeratorModeDefinition;

import java.util.Locale;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public class Commands {

	public static final SuggestionProvider<CommandSourceStack> MODERATION_MODE_SUGGESTIONS = SuggestionProviders.serverOnly(
		(server, ctx, suggestionsBuilder) -> {
			var entity = ctx.getSource().entity();
			if (entity instanceof ServerPlayer player) {
				return SuggestionContext.suggest(
					ModerationData.getInstance(server).getValidDefinitionNamesFor(player), suggestionsBuilder
				);
			}
			return Suggestions.empty();
		}
	);

	public static final SimpleCommandExceptionType MODERATION_MODE_INVALID = new SimpleCommandExceptionType(
			Component.literal("That moderation mode does not exist!")
	);

	public static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			registerModerationModeCommand(dispatcher);
		});
	}

	public static void registerModerationModeCommand(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(
			literal("mod").requires(PermissionPredicates.require(METAcraftLib.getID("mod"), PermissionLevel.ADMINS)).then(
				literal("define").requires(PermissionPredicates.require(METAcraftLib.getID("mod.define"), PermissionLevel.ADMINS)).then(
					literal("new").then(
						argument("mod", StringArgument.string()).executes(ctx -> {
							var name = StringArgument.getString(ctx, "mod").toLowerCase(Locale.ROOT);
							var data = ModerationData.getInstance(ctx.getSource().getServer());
							if (data.getDefinition(name).isPresent()) {
								ctx.getSource().sendFailure(Component.literal("That mode already exists."));
								return 0;
							}
							data.addModeratorDef(new ModeratorModeDefinition(name));
							ctx.getSource().sendSuccess(() -> Component.literal("Created mod definition " + name), true);
							return 1;
						})
					)
				).then(
					literal("remove").then(
						moderationDefinition("mod").executes(ctx -> {
							var def = getModerationDefinition(ctx, "mod");
							ModerationData.getInstance(ctx.getSource().getServer()).removeModeratorDef(def.getName());
							ctx.getSource().sendSuccess(() -> Component.literal("Removed mod definition " + def.getName()), true);
							return 1;
						})
					)
				).then(
					literal("set-vanish").then(
						moderationDefinition("mod").then(
							argument("vanish", BooleanArgument.bool()).executes(ctx -> {
								var def = getModerationDefinition(ctx, "mod");
								var state = BooleanArgument.getBool(ctx, "vanish");
								def.setVanish(state);
								ctx.getSource().sendSuccess(() -> Component.literal("Set vanish for " + def.getName() + " to " + state), true);
								return 1;
							})
						)
					)
				).then(
					literal("set-announce-advancements").then(
						moderationDefinition("mod").then(
							argument("announce-advancements", BooleanArgument.bool()).executes(ctx -> {
								var def = getModerationDefinition(ctx, "mod");
								var state = BooleanArgument.getBool(ctx, "announce-advancements");
								def.setAnnounceAdvancements(state);
								ctx.getSource().sendSuccess(() -> Component.literal("Set announce-advancements for " + def.getName() + " to " + state), true);
								return 1;
							})
						)
					)
				).then(
					literal("set-tamed-mob-follow").then(
						moderationDefinition("mod").then(
							argument("follow", BooleanArgument.bool()).executes(ctx -> {
								var def = getModerationDefinition(ctx, "mod");
								var state = BooleanArgument.getBool(ctx, "follow");
								def.setFollowedByTamedMobs(state);
								ctx.getSource().sendSuccess(() -> Component.literal("Set follow for " + def.getName() + " to " + state), true);
								return 1;
							})
						)
					)
				).then(
					literal("set-visible-to-entity-selectors").then(
						moderationDefinition("mod").then(
							argument("entity-selectors", BooleanArgument.bool()).executes(ctx -> {
								var def = getModerationDefinition(ctx, "mod");
								var state = BooleanArgument.getBool(ctx, "entity-selectors");
								def.setVisibleToEntitySelectors(state);
								ctx.getSource().sendSuccess(() -> Component.literal("Set entity-selectors for " + def.getName() + " to " + state), true);
								return 1;
							})
						)
					)
				).then(
					literal("set-grant-advancements").then(
						moderationDefinition("mod").then(
							argument("grant-advancements", BooleanArgument.bool()).executes(ctx -> {
								var def = getModerationDefinition(ctx, "mod");
								var state = BooleanArgument.getBool(ctx, "grant-advancements");
								def.setGrantAdvancements(state);
								ctx.getSource().sendSuccess(() -> Component.literal("Set grant-advancements for " + def.getName() + " to " + state), true);
								return 1;
							})
						)
					)
				).then(
					literal("set-separate-player-data").then(
						moderationDefinition("mod").then(
							argument("separate-player-data", BooleanArgument.bool()).executes(ctx -> {
								var def = getModerationDefinition(ctx, "mod");
								var state = BooleanArgument.getBool(ctx, "separate-player-data");
								def.setSeparatePlayerData(state);
								ctx.getSource().sendSuccess(() -> Component.literal("Set separate player data state for " + def.getName() + " to " + state), true);
								return 1;
							})
						)
					)
				).then(
					literal("set-enter-command").then(
						moderationDefinition("mod").then(
							CommandUtil.command("arg", 10, dispatcher, (ctx, command) -> {
								var mod = getModerationDefinition(ctx, "mod");
								ctx.getSource().getServer().getCommands().parseBox().parse(command, ParseContext.of(ctx.getSource())).unpack();
								mod.setEnterCommand(command);
								ctx.getSource().sendSuccess(() -> Component.literal("Set enter command to " + command + " for " + mod.getName()), true);
								return 1;
							})
						)
					)
				).then(
					literal("set-exit-command").then(
						moderationDefinition("mod").then(
							CommandUtil.command("arg", 10, dispatcher, (ctx, command) -> {
								var mod = getModerationDefinition(ctx, "mod");
								ctx.getSource().getServer().getCommands().parseBox().parse(command, ParseContext.of(ctx.getSource())).unpack();
								mod.setExitCommand(command);
								ctx.getSource().sendSuccess(() -> Component.literal("Set exit command to " + command + " for " + mod.getName()), true);
								return 1;
							})
						)
					)
				).then(
					literal("clear-enter-command").then(
						moderationDefinition("mod").executes(ctx -> {
							var mod = getModerationDefinition(ctx, "mod");
							mod.setEnterCommand(null);
							ctx.getSource().sendSuccess(() -> Component.literal("Removed enter command from " + mod.getName()), true);
							return 1;
						})
					)
				).then(
					literal("clear-exit-command").then(
						moderationDefinition("mod").executes(ctx -> {
							var mod = getModerationDefinition(ctx, "mod");
							mod.setExitCommand(null);
							ctx.getSource().sendSuccess(() -> Component.literal("Removed exit command from " + mod.getName()), true);
							return 1;
						})
					)
				).then(
					literal("get").then(
						moderationDefinition("mod").executes(ctx -> {
							var def = getModerationDefinition(ctx, "mod");
							ctx.getSource().sendSuccess(def::toText, false);
							return 1;
						})
					)
				)
			).then(
				literal("as").then(
					moderationDefinition("mod").executes(ctx -> {
						var player = ctx.getSource().getPlayerOrException();
						var def = getModerationDefinition(ctx, "mod");
						PlayerModerationState.setModeratorMode(player, def.getName());
						ctx.getSource().sendSuccess(() -> Component.literal("You are now in " + def.getName() + " mode."), true);
						return 1;
					})
				)
			).then(
				literal("set-default").then(
					moderationDefinition("mod").requires(
						PermissionPredicates.custom(ctx -> ctx.type() == PermissionContext.Type.PLAYER, false)
					).executes(ctx -> {
						var player = ctx.getSource().getPlayerOrException();
						var def = getModerationDefinition(ctx, "mod");
						((ModerationPlayerData) player).METAcraft_Moderation$setDefaultModerationMode(def.getName());
						ctx.getSource().sendSuccess(() -> Component.literal("Set default moderator mode to " + def.getName()), false);
						return 1;
					})
				).executes(ctx -> {
					var player = ctx.getSource().getPlayerOrException();
					((ModerationPlayerData) player).METAcraft_Moderation$setDefaultModerationMode(null);
					ctx.getSource().sendSuccess(() -> Component.literal("Removed default moderator mode."), false);
					return 1;
				})
			).then(
				literal("exit").executes(ctx -> {
					var player = ctx.getSource().getPlayerOrException();
					PlayerModerationState.removeModeratorMode(player);
					ctx.getSource().sendSuccess(() -> Component.literal("You are no longer in moderator mode."), true);
					return 1;
				})
			).executes(ctx -> {
				var player = ctx.getSource().getPlayerOrException();
				if (((ModerationPlayerData) player).METAcraft_Moderation$getModerationMode().isPresent()) {
					PlayerModerationState.removeModeratorMode(player);
					ctx.getSource().sendSuccess(() -> Component.literal("You are no longer in moderator mode."), true);
					return 1;
				}
				var defName = ((ModerationPlayerData) player).METAcraft_Moderation$getDefaultModerationMode();
				if (defName.isEmpty()) {
					ctx.getSource().sendSuccess(() -> Component.literal("You have no default mode set!"), false);
					return 0;
				}
				if (PlayerModerationState.setModeratorMode(player, defName.get())) {
					ctx.getSource().sendSuccess(() -> Component.literal("You are now in " + defName.get() + " mode."), true);
					return 1;
				} else {
					throw MODERATION_MODE_INVALID.create();
				}
			})
		);
	}


	static ArgumentBuilder<CommandSourceStack, ?> moderationDefinition(String arg) {
		return argument(arg, StringArgument.string()).suggests(MODERATION_MODE_SUGGESTIONS);
	}

	static ModeratorModeDefinition getModerationDefinition(CommandContext<CommandSourceStack> ctx, String arg) throws CommandSyntaxException {
		var name = StringArgument.getString(ctx, arg);
		if (!PlayerModerationState.canEnterModerationMode(ctx.getSource().getPlayerOrException(), name)) {
			throw MODERATION_MODE_INVALID.create();
		}
		return ModerationData.getInstance(ctx.getSource().getServer()).getDefinition(name).orElseThrow(
			MODERATION_MODE_INVALID::create
		);
	}

}
