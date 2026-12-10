package se.metacraft.core.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.LiteralMessage;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.TimeArgument;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import se.metacraft.core.METAcraftCore;
import se.metacraft.core.countdown.Countdown;
import se.metacraft.core.util.METAcraftCoreData;

import java.text.ParseException;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class CountdownCommand {
	private static final SimpleCommandExceptionType COUNTDOWN_ALREADY_RUNNING
		= new SimpleCommandExceptionType(new LiteralMessage("There is already a timer running."));
	private static final DynamicCommandExceptionType INVALID_DATE
		= new DynamicCommandExceptionType(dateString -> new LiteralMessage("The specified date '"+ dateString +"' is invalid, please use the format " + Countdown.DATE_FORMAT.toPattern()));
	private static final SimpleCommandExceptionType NO_ITEM_DISPLAY
		= new SimpleCommandExceptionType(new LiteralMessage("Please stand next to at least one text displayItems with the tag \"countdown\"."));
	private static final SimpleCommandExceptionType NO_COUNTDOWN
		= new SimpleCommandExceptionType(new LiteralMessage("There is no countdown right now"));

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext registryAccess) {
		dispatcher.register(
			Commands.literal("countdown")
				.requires(PermissionPredicates.require(METAcraftCore.getID("countdown"), PermissionLevel.GAMEMASTERS))
				.then(
					Commands.literal("init")
						.then(
							Commands.argument("date", StringArgument.greedyString())
								.executes(context -> {
									CommandSourceStack source = context.getSource();
									METAcraftCoreData data = METAcraftCoreData.getInstance(source.getServer());
									if (data.getCountdown().isPresent())
										throw COUNTDOWN_ALREADY_RUNNING.create();

									String dateString = StringArgument.getString(context, "date");
									Date date;
									try {
										date = Countdown.DATE_FORMAT.parse(dateString);
									} catch (ParseException e) {
										throw INVALID_DATE.create(dateString);
									}

									BlockPos center = BlockPos.containing(source.getPosition());
									List<UUID> entityUuids = source.getLevel().getEntitiesOfClass(Display.TextDisplay.class, AABB.encapsulatingFullBlocks(
											center.south(20).east(20).below(20),
											center.north(20).west(20).above(20)
										), entity -> entity.entityTags().contains("countdown"))
										.stream()
										.map(Entity::getUUID)
										.toList();

									if (entityUuids.isEmpty()) throw NO_ITEM_DISPLAY.create();

									Countdown countdown = new Countdown(date, entityUuids);
									data.setCountdown(Optional.of(countdown));
									return 1;
								})
						)
				)
				.then(
					Commands.literal("date")
						.then(
							Commands.argument("date", StringArgument.greedyString())
								.executes(context -> {
									Countdown countdown = getCountdownRequired(context.getSource().getServer(), context);
									String dateString = StringArgument.getString(context, "date");
									Date date;
									try {
										date = Countdown.DATE_FORMAT.parse(dateString);
									} catch (ParseException e) {
										throw INVALID_DATE.create(dateString);
									}

									countdown.setDate(date);
									context.getSource().sendSystemMessage(Component.literal("Set the date to " + date.toString() + " (" + countdown.getTimeLeftString() + " left)"));

									return 1;
								})
						)
						.executes(context -> {
							Countdown countdown = getCountdownRequired(context.getSource().getServer(), context);

							context.getSource().sendSystemMessage(Component.literal(countdown.getDate().toString()));

							return 1;
						})
				)
				.then(
					Commands.literal("stop")
						.executes(context -> {
							METAcraftCoreData data = METAcraftCoreData.getInstance(context.getSource().getServer());
							if (data.getCountdown().isEmpty())
								throw NO_COUNTDOWN.create();

							data.setCountdown(Optional.empty());

							context.getSource().sendSystemMessage(Component.literal("The countdown was stopped"));

							return 1;
						})
				)
				.then(
					Commands.literal("interval")
						.then(
							Commands.argument("interval", TimeArgument.time(1))
								.executes(context -> {
									int interval = IntegerArgument.getInteger(context, "interval");
									Countdown countdown = getCountdownRequired(context.getSource().getServer(), context);
									countdown.setInterval(interval);
									context.getSource().sendSystemMessage(Component.literal("Set the interval to "+ interval + " ticks"));
									return 1;
								})
						)
						.executes(context -> {
							Countdown countdown = getCountdownRequired(context.getSource().getServer(), context);
							int interval = countdown.getInterval();
							context.getSource().sendSystemMessage(Component.literal("The interval is currently set to "+ interval));
							return 1;
						})
				)
				.then(
					Commands.literal("action")
						.then(
							Commands.literal("add")
								.then(
									Commands.argument("name", StringArgument.word())
										.then(
											Commands.argument("activationMillis", IntegerArgument.integer(0))
												.then(
													Commands.argument("command", StringArgument.greedyString())
														.executes(context -> {
															Countdown countdown = getCountdownRequired(context.getSource().getServer(), context);
															String name = StringArgument.getString(context, "name");
															int activationMillis = IntegerArgument.getInteger(context, "activationMillis");
															String command = StringArgument.getString(context, "command");

															countdown.addAction(new Countdown.Action(name, activationMillis, command));
															context.getSource().sendSystemMessage(Component.literal("Added action \""+ name +"\" to be executed at "+ activationMillis +" ms: /"+ command));
															return 1;
														})
												)
										)
								)
						)
						.then(
							Commands.literal("remove")
								.then(
									Commands.argument("name", StringArgument.word())
										.suggests(SuggestionProviders.serverOnly(
											(server, context, builder) -> {
												Countdown countdown = getCountdownRequired(server, context);
												for (Countdown.Action action : countdown.getActions()) {
													if (action.name().startsWith(builder.getRemaining())) {
														builder.suggest(action.name());
													}
												}
												return builder.buildFuture();
											}
										))
										.executes(context -> {
											Countdown countdown = getCountdownRequired(context.getSource().getServer(), context);
											String name = StringArgument.getString(context, "name");
											boolean removed = countdown.removeAction(name);
											if (removed) {
												context.getSource().sendSystemMessage(Component.literal("Removed action \""+ name +"\"."));
											} else {
												context.getSource().sendSystemMessage(Component.literal("No action with the name \""+ name +"\" was found."));
											}
											return 1;
										})
								)
						)
						.then(
							Commands.literal("list")
								.executes(context -> {
									Countdown countdown = getCountdownRequired(context.getSource().getServer(), context);
									List<Countdown.Action> actions = countdown.getActions();
									if (actions.isEmpty()) {
										context.getSource().sendSystemMessage(Component.literal("There are no actions defined."));
									} else {
										context.getSource().sendSystemMessage(Component.literal("Defined actions:"));
										for (Countdown.Action action : actions) {
											context.getSource().sendSystemMessage(Component.literal(
												"- \""+ action.name() +"\" at "+ action.activationMillis() +" ms: /"+ action.command()
											));
										}
									}
									return 1;
								})
						)
				)
				.then(
					Commands.literal("update-entities")
						.executes(context -> {
							Countdown countdown = getCountdownRequired(context.getSource().getServer(), context);
							BlockPos center = BlockPos.containing(context.getSource().getPosition());
							List<UUID> entityUuids = context.getSource().getLevel().getEntitiesOfClass(Display.TextDisplay.class, AABB.encapsulatingFullBlocks(
									center.south(20).east(20).below(20),
									center.north(20).west(20).above(20)
								), entity -> entity.entityTags().contains("countdown"))
								.stream()
								.map(Entity::getUUID)
								.toList();

							if (entityUuids.isEmpty()) throw NO_ITEM_DISPLAY.create();

							countdown.updateEntityUuids(entityUuids);
							context.getSource().sendSystemMessage(Component.literal("Updated countdown displayItems entities, now using " + entityUuids.size() + " entities."));
							return 1;
						})
				)
		);
	}

	/**
	 * Get the current countdown or throw a fitting exception if it doesn't exist.
	 *
	 * @return The {@link Countdown}
	 * @throws CommandSyntaxException If there is no active {@link Countdown}
	 */
	public static Countdown getCountdownRequired(MinecraftServer server, CommandContext<?> ctx) throws CommandSyntaxException {
		METAcraftCoreData data = METAcraftCoreData.getInstance(server);
		return data.getCountdown().orElseThrow(NO_COUNTDOWN::create);
	}

}
