package se.metacraft.winter_dungeons.mc.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import se.metacraft.winter_dungeons.core.boss.MinionKind;
import se.metacraft.winter_dungeons.core.bridge.BridgeSettings;
import se.metacraft.winter_dungeons.core.dungeon.BossPoint;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonEdit;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.Dungeons;
import se.metacraft.winter_dungeons.core.dungeon.SpawnPoint;
import se.metacraft.winter_dungeons.core.dungeon.Trigger;
import se.metacraft.winter_dungeons.core.dungeon.ValleyLayout;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawPlace;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawRun;
import se.metacraft.winter_dungeons.core.maze.MazeSettings;
import se.metacraft.winter_dungeons.core.rails.RailsMarkers;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.Variant;
import se.metacraft.winter_dungeons.core.room.VariantMarkers;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.InfoLine;
import se.metacraft.winter_dungeons.core.setup.Selection;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.board.BoardSigns;
import se.metacraft.winter_dungeons.mc.board.DifficultyBoards;
import se.metacraft.winter_dungeons.mc.maze.Maze;
import se.metacraft.winter_dungeons.mc.presents.PresentsData;
import se.metacraft.winter_dungeons.mc.rails.Rails;
import se.metacraft.winter_dungeons.mc.room.RoomController;
import se.metacraft.winter_dungeons.mc.room.VariantPicksData;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.RunMobs;
import se.metacraft.winter_dungeons.mc.run.RunScores;
import se.metacraft.winter_dungeons.mc.util.Chat;
import se.metacraft.winter_dungeons.mc.stats.StatsBoards;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;
import java.util.Objects;
import java.util.Arrays;
import java.util.Set;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * {@code /dungeon ...} admin commands (SPEC.md section 8). All need op level 2 and confirm in chat.
 * Commands only translate between Minecraft and the rules core; refusals are
 * {@link DungeonException}s whose message is shown in red.
 */
public final class DungeonCommands {
	private static final String NAME = "name";

	private static final SuggestionProvider<CommandSourceStack> DUNGEON_NAMES = SuggestionProviders.serverOnly(
		(server, context, builder) ->
			SuggestionContext.suggest(
				DungeonsServer.get().dungeons().all().stream().map(Dungeon::name), builder)
	);

	private static final String TRIGGER = "trigger";

	/** Box Triggers of the Dungeon named in the command. */
	private static final SuggestionProvider<CommandSourceStack> BOX_TRIGGERS = SuggestionProviders.serverOnly(
		(server, context, builder) ->
			SuggestionContext.suggest(suggestedDungeon(context)
				.map(d -> d.triggers().stream().map(Trigger::name).toList()).orElse(List.of()), builder)
	);

	/** {@code start}, the box Triggers and Trigger names already used by spawn points or the Boss. */
	private static final SuggestionProvider<CommandSourceStack> ALL_TRIGGERS = SuggestionProviders.serverOnly(
		(server, context, builder) -> {
			Set<String> names = new LinkedHashSet<>();
			names.add(Trigger.START);
			suggestedDungeon(context).ifPresent(d -> {
				d.triggers().forEach(t -> names.add(t.name()));
				names.addAll(d.usedTriggers());
			});
			return SuggestionContext.suggest(names, builder);
		}
	);

	private static final SuggestionProvider<CommandSourceStack> MOB_TYPES = SuggestionProviders.serverOnly(
		(server, context, builder) ->
			SuggestionContext.suggestResource(
				RunMobs.mobTypeIds(server).stream().map(Identifier::parse), builder)
	);

	/** Krampus' minions too. */
	private static final SuggestionProvider<CommandSourceStack> MAZE_MOB_TYPES = SuggestionProviders.serverOnly(
		(server, context, builder) ->
			SuggestionContext.suggestResource(Stream.concat(Arrays.stream(MinionKind.values()).map(MinionKind::id),
				RunMobs.mobTypeIds(server).stream()).map(Identifier::parse), builder)
	);

	private static final SuggestionProvider<CommandSourceStack> SPAWN_POINT_NUMBERS = SuggestionProviders.serverOnly(
		(server, context, builder) ->
			SuggestionContext.suggest(suggestedDungeon(context)
				.map(d -> d.spawnPoints().stream().map(p -> Integer.toString(p.number())).toList())
				.orElse(List.of()), builder)
	);

	private static final String SELECTION = "selection";
	private static final String NUMBER = "number";
	private static final String VARIANT = "variant";
	private static final String BLOCKS = "blocks";
	private static final String SCHEME = "scheme";
	private static final String DISPLAY_NAME = "text";
	/** {@code displayname reset} goes back to the Dungeon name. */
	private static final String RESET = "reset";

	private static final SuggestionProvider<CommandSourceStack> SCHEME_NAMES = SuggestionProviders.serverOnly(
		(server, context, builder) ->
			SuggestionContext.suggest(DungeonsServer.get().config().schemes().names(), builder)
	);

	private DungeonCommands() {
	}

	private static Optional<Dungeon> suggestedDungeon(CommandContext<?> context) {
		return DungeonsServer.get().dungeons().get(StringArgument.getString(context, NAME));
	}

	@FunctionalInterface
	private interface Body {
		int run(CommandContext<CommandSourceStack> context) throws CommandSyntaxException, DungeonException;
	}

	/** Changes one part of a Dungeon, or refuses to. */
	@FunctionalInterface
	private interface Setter<T> {
		void set(Dungeon dungeon, T value) throws DungeonException;
	}

	/** Changes the marker at a block, or refuses to. */
	@FunctionalInterface
	private interface MarkerChange {
		VariantMarkers apply(VariantMarkers markers, BlockLocation at) throws DungeonException;
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		// For players, not admins: the cart of Room 1 back to its start (SPEC.md section 18).
		dispatcher.register(Commands.literal("dungeoncart").then(Commands.literal("reset")
				.executes(c -> Rails.resetCart(c.getSource().getPlayerOrException()))));
		// For players: the breakdown of their latest Run's rank (the [Details] at the end of a Run).
		dispatcher.register(Commands.literal(RunScores.COMMAND)
				.executes(c -> RunScores.showLatest(c.getSource().getPlayerOrException())));
		dispatcher.register(Commands.literal("dungeon")
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.literal("create")
						.then(Commands.argument(NAME, StringArgument.word())
								.executes(guard(DungeonCommands::create))))
				.then(Commands.literal("delete")
						.then(dungeonArgument().executes(guard(DungeonCommands::delete))))
				.then(Commands.literal("list").executes(guard(DungeonCommands::list)))
				.then(Commands.literal("reload").executes(guard(DungeonCommands::reload)))
				.then(selectorCommands())
				.then(dungeonArgument()
						.then(Commands.literal("info").executes(guard(DungeonCommands::info)))
						.then(Commands.literal("open").executes(guard(DungeonCommands::open)))
						.then(Commands.literal("close").executes(guard(DungeonCommands::close)))
						.then(Commands.literal("stop").executes(guard(DungeonCommands::stop)))
						.then(Commands.literal("show").executes(guard(DungeonCommands::show)))
						.then(Commands.literal("valley").executes(guard(DungeonCommands::setUpValley)))
						.then(Commands.literal("setstart")
								.executes(guard(c -> setPoint(c, "Start Point", Dungeon::setStart))))
						.then(Commands.literal("setexit")
								.executes(guard(c -> setPoint(c, "Exit Point", Dungeon::setExit))))
						.then(Commands.literal("queue")
								.then(Commands.literal("pos1")
										.executes(guard(c -> setCorner(c, "Queue Zone pos1", Dungeon::setQueuePos1))))
								.then(Commands.literal("pos2")
										.executes(guard(c -> setCorner(c, "Queue Zone pos2", Dungeon::setQueuePos2))))
								.then(selection(c -> "Queue Zone", Dungeon::setQueuePos1, Dungeon::setQueuePos2)))
						.then(Commands.literal("board").executes(guard(DungeonCommands::board)))
						.then(Commands.literal("statsboard").executes(guard(DungeonCommands::statsBoard))
								.then(Commands.literal("remove").executes(guard(DungeonCommands::removeStatsBoard))))
						.then(Commands.literal("theme")
								.then(Commands.argument(SCHEME, StringArgument.word()).suggests(SCHEME_NAMES)
										.executes(guard(DungeonCommands::setScheme))))
						.then(Commands.literal("displayname")
								.then(Commands.argument(DISPLAY_NAME, StringArgument.greedyString())
										.suggests(SuggestionProviders.serverOnly((s, c, b) -> SuggestionContext.suggest(List.of(RESET), b)))
										.executes(guard(DungeonCommands::setDisplayName))))
						.then(Commands.literal("settime")
								.then(Commands.argument("minutes", IntegerArgument.integer())
										.executes(guard(DungeonCommands::setTime))))
						.then(Commands.literal("maxplayers")
								.then(Commands.literal("none")
										.executes(guard(c -> setMaxPlayers(c, OptionalInt.empty()))))
								.then(Commands.argument("count", IntegerArgument.integer())
										.executes(guard(c -> setMaxPlayers(c,
												OptionalInt.of(IntegerArgument.getInteger(c, "count")))))))
						.then(Commands.literal("trigger")
								.then(Commands.literal("remove")
										.then(Commands.argument(TRIGGER, StringArgument.word()).suggests(BOX_TRIGGERS)
												.executes(guard(DungeonCommands::removeTrigger))))
								.then(Commands.argument(TRIGGER, StringArgument.word()).suggests(BOX_TRIGGERS)
										.then(Commands.literal("pos1")
												.executes(guard(c -> setTriggerCorner(c, "pos1", Dungeon::setTriggerPos1))))
										.then(Commands.literal("pos2")
												.executes(guard(c -> setTriggerCorner(c, "pos2", Dungeon::setTriggerPos2))))
										.then(Commands.literal(SELECTION).executes(guard(c -> setSelection(c, "Trigger " + trigger(c),
												(d, box) -> {
													d.setTriggerPos1(trigger(c), box.lowest());
													d.setTriggerPos2(trigger(c), box.highest());
												}))))))
						.then(roomCommands())
						.then(Commands.literal("bossspawn")
								.then(Commands.argument(TRIGGER, StringArgument.word()).suggests(ALL_TRIGGERS)
										.executes(guard(DungeonCommands::setBossPoint))))
						.then(Commands.literal("mobspawn")
								.then(Commands.literal("remove")
										.then(Commands.literal("nearest").executes(guard(DungeonCommands::removeNearestSpawnPoint)))
										.then(Commands.argument("number", IntegerArgument.integer()).suggests(SPAWN_POINT_NUMBERS)
												.executes(guard(DungeonCommands::removeSpawnPoint))))
								.then(Commands.argument(TRIGGER, StringArgument.word()).suggests(ALL_TRIGGERS)
										.then(Commands.argument("type", IdentifierArgument.id()).suggests(MOB_TYPES)
												.then(Commands.argument("count", IntegerArgument.integer())
														.executes(guard(DungeonCommands::addSpawnPoint))))))));
	}

	/** {@code selector ...}: the tool, and what it has selected (SPEC.md section 17). */
	private static LiteralArgumentBuilder<CommandSourceStack> selectorCommands() {
		LiteralArgumentBuilder<CommandSourceStack> expand = Commands.literal("expand");
		for (Selection.Direction to : Selection.Direction.values()) {
			expand.then(Commands.literal(to.key()).then(Commands.argument(BLOCKS, IntegerArgument.integer())
					.executes(guard(c -> {
						ServerPlayer player = c.getSource().getPlayerOrException();
						Selector.set(player, Selector.of(player).expand(to, IntegerArgument.getInteger(c, BLOCKS)));
						return describeSelection(c, player);
					}))));
		}
		return Commands.literal("selector")
				.executes(guard(c -> {
					ServerPlayer player = c.getSource().getPlayerOrException();
					if (!player.getInventory().add(Selector.tool())) {
						throw new DungeonException("Your inventory is full");
					}
					c.getSource().sendSuccess(() -> Chat.message("Left-click a block for pos1, right-click for pos2"
							+ " (sneak + right-click: where you are); then end a setup command with " + SELECTION), false);
					return 1;
				}))
				.then(Commands.literal("pos1").executes(guard(c -> {
					ServerPlayer player = c.getSource().getPlayerOrException();
					Selector.set(player, "pos1", player.blockPosition(), Selection::withPos1);
					return 1;
				})))
				.then(Commands.literal("pos2").executes(guard(c -> {
					ServerPlayer player = c.getSource().getPlayerOrException();
					Selector.set(player, "pos2", player.blockPosition(), Selection::withPos2);
					return 1;
				})))
				.then(Commands.literal("clear").executes(guard(c -> {
					ServerPlayer player = c.getSource().getPlayerOrException();
					Selector.set(player, Selection.NONE);
					return describeSelection(c, player);
				})))
				.then(expand);
	}

	private static int describeSelection(CommandContext<CommandSourceStack> context, ServerPlayer player) {
		context.getSource().sendSuccess(() -> Chat.message("Selected: " + Selector.of(player).describe()), false);
		return 1;
	}

	/** {@code selection}: both corners at once, from the selector tool. */
	private static LiteralArgumentBuilder<CommandSourceStack> selection(Function<CommandContext<CommandSourceStack>, String> label,
			Setter<BlockLocation> pos1, Setter<BlockLocation> pos2) {
		return Commands.literal(SELECTION).executes(guard(c -> setSelection(c, label.apply(c), (d, box) -> {
			pos1.set(d, box.lowest());
			pos2.set(d, box.highest());
		})));
	}

	private static int setSelection(CommandContext<CommandSourceStack> context, String label,
			Setter<BlockBox> setter) throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		BlockBox box = Selector.of(context.getSource().getPlayerOrException()).requireBox();
		setter.set(dungeon, box);
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), label + " set to " + DungeonInfo.describeBox(box) + " (" + box.size() + ")"));
		return 1;
	}

	/** A Variant of another size than its Slot can't be saved. */
	private static int warnOfSize(CommandContext<CommandSourceStack> context, Room room, int result) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		BlockBox slot = dungeon.room(room).slot();
		BlockBox build = dungeon.requireVariant(room, variantName(context)).build();
		if (slot != null && build != null && !slot.size().equals(build.size())) {
			context.getSource().sendFailure(Chat.error("It is " + build.size() + ", but the " + room.displayName() + " Slot is "
					+ slot.size()));
		}
		return result;
	}

	/** {@code room <room> ...}: what all Rooms share (SPEC.md section 16). */
	private static LiteralArgumentBuilder<CommandSourceStack> roomCommands() {
		LiteralArgumentBuilder<CommandSourceStack> rooms = Commands.literal("room");
		for (Room room : Room.values()) {
			String gate = room.displayName() + " Gate ";
			RequiredArgumentBuilder<CommandSourceStack, String> variant = Commands.argument(VARIANT, StringArgument.word());
			LiteralArgumentBuilder<CommandSourceStack> commands = Commands.literal(room.key());
			if (room == Room.RAILS) {
				railsCommands(commands);
			} else if (room == Room.BRIDGE) {
				bridgeCommands(commands);
			} else if (room == Room.MAZE) {
				mazeCommands(commands);
			}
			rooms.then(commands
					.then(Commands.literal("gate")
							.then(Commands.literal("pos1").executes(guard(c ->
									setCorner(c, gate + "pos1", (d, corner) -> d.setRoomGatePos1(room, corner)))))
							.then(Commands.literal("pos2").executes(guard(c ->
									setCorner(c, gate + "pos2", (d, corner) -> d.setRoomGatePos2(room, corner)))))
							.then(selection(c -> room.displayName() + " Gate", (d, corner) -> d.setRoomGatePos1(room, corner),
									(d, corner) -> d.setRoomGatePos2(room, corner))))
					.then(Commands.literal("checkpoint").executes(guard(c ->
							setPoint(c, room.displayName() + " checkpoint", (d, at) -> d.setRoomCheckpoint(room, at)))))
					.then(Commands.literal("slot")
							.then(Commands.literal("pos1").executes(guard(c -> setCorner(c, room.displayName() + " Slot pos1",
									(d, corner) -> dungeons().setRoomSlotPos1(d, room, corner)))))
							.then(Commands.literal("pos2").executes(guard(c -> setCorner(c, room.displayName() + " Slot pos2",
									(d, corner) -> dungeons().setRoomSlotPos2(d, room, corner)))))
							.then(Commands.literal(SELECTION).executes(guard(c -> setSelection(c, room.displayName() + " Slot",
									(d, box) -> dungeons().setRoomSlot(d, room, box.lowest(), box.highest()))))))
					.then(Commands.literal("variant").then(variant
							.suggests(SuggestionProviders.serverOnly(
								(s, c, b) -> SuggestionContext.suggest(suggestedDungeon(c).stream()
									.flatMap(d -> d.room(room).variants().stream()).map(Variant::name), b)
							))
							.then(Commands.literal("pos1").executes(guard(c -> warnOfSize(c, room, setCorner(c, variantLabel(c, room) + " pos1",
									(d, corner) -> d.setVariantPos1(room, variantName(c), corner))))))
							.then(Commands.literal("pos2").executes(guard(c -> warnOfSize(c, room, setCorner(c, variantLabel(c, room) + " pos2",
									(d, corner) -> d.setVariantPos2(room, variantName(c), corner))))))
							.then(Commands.literal(SELECTION).executes(guard(c -> warnOfSize(c, room, setSelection(c, variantLabel(c, room),
									(d, box) -> {
										d.setVariantPos1(room, variantName(c), box.lowest());
										d.setVariantPos2(room, variantName(c), box.highest());
									})))))
							.then(Commands.literal("save").executes(guard(c -> saveVariant(c, room))))
							.then(Commands.literal("remove").executes(guard(c -> removeVariant(c, room))))))
					.then(Commands.literal("remove").executes(guard(c -> removeRoom(c, room))))
					.then(Commands.literal("clear").executes(guard(c -> clearRoom(c, room)))));
		}
		return rooms;
	}

	/** {@code room bridge ...}: what only the Bridge has. */
	private static void bridgeCommands(LiteralArgumentBuilder<CommandSourceStack> bridge) {
		RequiredArgumentBuilder<CommandSourceStack, Integer> number = Commands.argument(NUMBER, IntegerArgument.integer());
		bridge.then(Commands.literal("snowman").then(number
						.suggests(SuggestionProviders.serverOnly(
							(s, c, b) -> SuggestionContext.suggest(
								IntStream.rangeClosed(1, BridgeSettings.SNOWMEN).mapToObj(Integer::toString), b)
						))
						.executes(guard(c -> setPoint(c, "Bridge snowman " + number(c),
								(d, at) -> d.setBridgeSnowman(number(c), at))))))
				.then(Commands.literal("farside")
						.then(Commands.literal("pos1").executes(guard(c ->
								setCorner(c, "Bridge far side pos1", Dungeon::setBridgeFarPos1))))
						.then(Commands.literal("pos2").executes(guard(c ->
								setCorner(c, "Bridge far side pos2", Dungeon::setBridgeFarPos2))))
						.then(selection(c -> "Bridge far side", Dungeon::setBridgeFarPos1, Dungeon::setBridgeFarPos2)))
				.then(Commands.literal("bounds")
						.then(Commands.literal("pos1").executes(guard(c ->
								setCorner(c, "Bridge bounds pos1", Dungeon::setBridgeBoundsPos1))))
						.then(Commands.literal("pos2").executes(guard(c ->
								setCorner(c, "Bridge bounds pos2", Dungeon::setBridgeBoundsPos2))))
						.then(selection(c -> "Bridge bounds", Dungeon::setBridgeBoundsPos1, Dungeon::setBridgeBoundsPos2)))
				.then(Commands.literal("jigsaw")
						.then(Commands.literal("add").executes(guard(DungeonCommands::addJigsaw)))
						.then(Commands.literal("remove").then(Commands.argument(NUMBER, IntegerArgument.integer())
								.suggests(SuggestionProviders.serverOnly(
									(s, c, b) -> SuggestionContext.suggest(IntStream.rangeClosed(1, suggestedDungeon(c)
											.map(d -> d.room(Room.BRIDGE).bridge().jigsaws().size()).orElse(0))
										.mapToObj(Integer::toString), b)
								))
								.executes(guard(DungeonCommands::removeJigsaw)))))
				.then(Commands.literal("final").executes(guard(DungeonCommands::setFinalJigsaw)))
				.then(Commands.literal("present")
						.then(Commands.literal("add").executes(guard(DungeonCommands::addBridgePresent)))
						.then(Commands.literal("remove").then(Commands.argument(NUMBER, IntegerArgument.integer())
								.suggests(SuggestionProviders.serverOnly(
									(s, c, b) -> SuggestionContext.suggest(IntStream.rangeClosed(1, suggestedDungeon(c)
											.map(d -> d.room(Room.BRIDGE).bridge().presents().size()).orElse(0))
										.mapToObj(Integer::toString), b)
								))
								.executes(guard(DungeonCommands::removeBridgePresent)))));
	}

	/** {@code room maze ...}: what only the Maze has (SPEC.md section 16, Room 4). */
	private static void mazeCommands(LiteralArgumentBuilder<CommandSourceStack> maze) {
		maze.then(Commands.literal("corner").executes(guard(DungeonCommands::setMazeCorner)))
				.then(Commands.literal("starter").executes(guard(DungeonCommands::setMazeStarter)))
				.then(Commands.literal("exit").executes(guard(DungeonCommands::setMazeExit)))
				.then(Commands.literal("mob")
						.then(Commands.literal("add").then(Commands.argument("type", IdentifierArgument.id()).suggests(MAZE_MOB_TYPES)
								.executes(guard(c -> addMazeMob(c, 1)))
								.then(Commands.argument("weight", IntegerArgument.integer())
										.executes(guard(c -> addMazeMob(c, IntegerArgument.getInteger(c, "weight")))))))
						.then(Commands.literal("remove").then(Commands.argument("type", IdentifierArgument.id())
								.suggests(SuggestionProviders.serverOnly(
									(s, c, b) -> SuggestionContext.suggest(suggestedDungeon(c).stream()
										.flatMap(d -> d.room(Room.MAZE).maze().mobs().stream()).map(MazeSettings.MobEntry::type), b)
								))
								.executes(guard(DungeonCommands::removeMazeMob)))))
				.then(Commands.literal("mobcount").then(Commands.argument(NUMBER, IntegerArgument.integer())
						.executes(guard(DungeonCommands::setMazeMobCount))))
				.then(Commands.literal("arena")
						.then(Commands.literal("on").executes(guard(c -> setMazeArena(c, true))))
						.then(Commands.literal("off").executes(guard(c -> setMazeArena(c, false)))));
	}

	/** Whether the Boss arena is built outside the maze's exit (SPEC.md section 18). */
	private static int setMazeArena(CommandContext<CommandSourceStack> context, boolean on) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		dungeons().setMazeArena(dungeon, on);
		DungeonsServer.get().save(dungeon);
		BlockBox arena = dungeon.room(Room.MAZE).maze().arenaBox();
		confirm(context, Chat.about(dungeon.name(), !on ? "No Boss arena is built at the maze's exit any more"
				: arena == null ? "The Boss arena will be built at the maze's exit once corner and exit are set"
				: "The Boss arena will stand at " + DungeonInfo.describeBox(arena)));
		return 1;
	}

	/** The admin stands on the grid's north-west corner. */
	private static int setMazeCorner(CommandContext<CommandSourceStack> context)
			throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		ServerPlayer player = context.getSource().getPlayerOrException();
		dungeons().setMazeCorner(dungeon, location(player, player.blockPosition()));
		DungeonsServer.get().save(dungeon);
		BlockBox box = dungeon.mazeBox().orElseThrow();
		confirm(context, Chat.about(dungeon.name(), "The maze's grid will be " + box.size() + ", from "
				+ box.lowest().blockCoords() + " to " + box.highest().blockCoords()));
		return 1;
	}

	/** The globe joins the edge cell nearest to the admin. */
	private static int setMazeStarter(CommandContext<CommandSourceStack> context)
			throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		ServerPlayer player = context.getSource().getPlayerOrException();
		dungeons().setMazeStarter(dungeon, location(player, player.blockPosition()));
		DungeonsServer.get().save(dungeon);
		MazeSettings settings = dungeon.room(Room.MAZE).maze();
		confirm(context, Chat.about(dungeon.name(), "The globe joins the maze at " + settings.starter().text()
				+ " and will stand at " + DungeonInfo.describeBox(settings.globeBox())));
		return 1;
	}

	/** The exit is in the edge cell nearest to the admin. */
	private static int setMazeExit(CommandContext<CommandSourceStack> context) throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		ServerPlayer player = context.getSource().getPlayerOrException();
		BlockBox gate = dungeon.room(Room.MAZE).gate();
		dungeon.setMazeExit(location(player, player.blockPosition()));
		DungeonsServer.get().save(dungeon);
		MazeSettings settings = dungeon.room(Room.MAZE).maze();
		confirm(context, Chat.about(dungeon.name(), "The maze's exit is at " + settings.exit().text() + ", its door "
				+ DungeonInfo.describeBox(settings.door())
				+ (Objects.equals(gate, dungeon.room(Room.MAZE).gate()) ? "" : ", and the Maze Gate is its door")));
		return 1;
	}

	private static int addMazeMob(CommandContext<CommandSourceStack> context, int weight) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		String id = IdentifierArgument.getId(context, "type").toString();
		dungeon.addMazeMob(id, weight, type -> Maze.mobSize(context.getSource().getServer(), type));
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "Maze mob " + DungeonInfo.mobName(id) + " added with weight " + weight));
		return 1;
	}

	private static int removeMazeMob(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		String id = IdentifierArgument.getId(context, "type").toString();
		dungeon.removeMazeMob(id);
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "Maze mob " + DungeonInfo.mobName(id) + " removed"));
		return 1;
	}

	private static int setMazeMobCount(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		dungeon.setMazeMobCount(number(context));
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "Maze mobs set to " + number(context) + " (before scaling)"));
		return 1;
	}

	/** A place for a 4x4 jigsaw: the admin stands with their back to the wall, at the bottom middle. */
	private static int addJigsaw(CommandContext<CommandSourceStack> context) throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		int number = dungeon.addJigsaw(pointOf(context.getSource().getPlayerOrException()));
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "Bridge jigsaw " + number + " set at " + BridgeSettings.describe(
				dungeon.room(Room.BRIDGE).bridge().jigsaws().get(number - 1), JigsawRun.SMALL_SIZE)));
		return 1;
	}

	private static int removeJigsaw(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		JigsawPlace removed = dungeon.removeJigsaw(number(context));
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "Bridge jigsaw " + number(context) + " removed from "
				+ BridgeSettings.describe(removed, JigsawRun.SMALL_SIZE) + " (later ones move up a number)"));
		return 1;
	}

	private static int addBridgePresent(CommandContext<CommandSourceStack> context)
			throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		Point spot = pointOf(context.getSource().getPlayerOrException());
		int number = dungeon.addBridgePresent(spot);
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "Bridge present spot " + number + " set at " + DungeonInfo.describe(spot)));
		return 1;
	}

	private static int removeBridgePresent(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		Point removed = dungeon.removeBridgePresent(number(context));
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "Bridge present spot " + number(context) + " removed from "
				+ DungeonInfo.describe(removed) + " (later ones move up a number)"));
		return 1;
	}

	private static int setFinalJigsaw(CommandContext<CommandSourceStack> context)
			throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		dungeon.setFinalJigsaw(pointOf(context.getSource().getPlayerOrException()));
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "Bridge final jigsaw set at " + BridgeSettings.describe(
				dungeon.room(Room.BRIDGE).bridge().finalJigsaw(), JigsawRun.FINAL_SIZE)));
		return 1;
	}

	/**
	 * {@code room rails ...}: what only Room 1 has (SPEC.md section 18): the area built anew before each Run, with its
	 * village, and the cart's markers, set where they are (a rail's place under the admin).
	 */
	private static void railsCommands(LiteralArgumentBuilder<CommandSourceStack> rails) {
		rails.then(Commands.literal("area")
						.then(Commands.literal("pos1").executes(guard(c -> setCorner(c, "Rails area pos1",
								(d, corner) -> dungeons().setRailsAreaPos1(d, corner)))))
						.then(Commands.literal("pos2").executes(guard(c -> setCorner(c, "Rails area pos2",
								(d, corner) -> dungeons().setRailsAreaPos2(d, corner)))))
						.then(Commands.literal(SELECTION).executes(guard(c -> setSelection(c, "Rails area",
								(d, box) -> dungeons().setRailsArea(d, box.lowest(), box.highest()))))))
				.then(Commands.literal("cartstart").executes(guard(c -> setRailMarker(c, "cart start",
						(m, at) -> RailsMarkers.cartStart(m, at, Side.ofYaw(c.getSource().getRotation().y))))))
				.then(Commands.literal("station").then(Commands.argument(NUMBER, IntegerArgument.integer())
						.executes(guard(c -> setRailMarker(c, "station " + number(c),
								(m, at) -> RailsMarkers.station(m, number(c), at))))
						.then(Commands.literal("remove").executes(guard(c -> changeRailsMarkers(c,
								"station " + number(c) + " removed", m -> RailsMarkers.removeStation(m, number(c))))))))
				.then(Commands.literal("gateend").executes(guard(c -> setRailMarker(c, "gate end", RailsMarkers::gateEnd))))
				.then(Commands.literal("entrance").executes(guard(c -> {
					Point point = pointOf(c.getSource().getPlayerOrException());
					return changeRailsMarkers(c, "entrance set at " + DungeonInfo.describe(point),
							m -> RailsMarkers.entrance(m, point));
				})))
				.then(Commands.literal("ground").executes(guard(DungeonCommands::forgetRailsGround)));
	}

	private static String trigger(CommandContext<CommandSourceStack> context) {
		return StringArgument.getString(context, TRIGGER);
	}

	/** Where a rail would lie under the admin. */
	private static int setRailMarker(CommandContext<CommandSourceStack> context, String label,
			MarkerChange change) throws CommandSyntaxException, DungeonException {
		BlockLocation at = Rails.railAt(context.getSource().getPlayerOrException());
		return changeRailsMarkers(context, label + " set at " + DungeonInfo.describe(at), m -> change.apply(m, at));
	}

	private static int changeRailsMarkers(CommandContext<CommandSourceStack> context, String what,
			DungeonEdit<VariantMarkers> change) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		dungeon.setRailsMarkers(change);
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "Rails " + what));
		return 1;
	}

	/**
	 * {@code room rails ground}: the area's ground is taken from the world again before the next Run, as it is then.
	 * For when the admin changed the area's landscape; never while a village stands there.
	 */
	private static int forgetRailsGround(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		BlockBox area = dungeon.room(Room.RAILS).rails().area();
		if (area == null) {
			throw new DungeonException("Set the Rails area first");
		}
		try {
			java.nio.file.Files.deleteIfExists(DungeonsServer.get().store().villageGroundFile(dungeon.name(), area));
		} catch (java.io.IOException e) {
			throw new DungeonException("The saved ground can't be deleted: " + e.getMessage());
		}
		confirm(context, Chat.about(dungeon.name(), "The Rails area's ground will be taken from the world as it is before"
				+ " the next Run: make sure no village stands there then"));
		return 1;
	}

	/** {@code valley}: the whole Dungeon in the Snowy Valley dimension (SPEC.md section 18). */
	private static int setUpValley(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		MinecraftServer server = context.getSource().getServer();
		if (RunController.level(server, ValleyLayout.DIMENSION) == null) {
			throw new DungeonException("The dimension " + ValleyLayout.DIMENSION + " doesn't exist - restart the server once");
		}
		if (DungeonsServer.get().runs().isLocked(dungeon.name())) {
			throw new DungeonException(dungeon.name() + " has an active Run - stop it first");
		}
		List<String> notes = dungeons().applyValley(dungeon, ValleyLayout.bundled());
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "Set up in the Snowy Valley (" + ValleyLayout.DIMENSION
				+ "): start in the village, Rails to the ice wall, the castle's hall to the maze, the Boss arena after it"
				+ (notes.isEmpty() ? "" : "; " + String.join("; ", notes))
				+ ". Queue Zone, board and Exit Point stay as they are"));
		return 1;
	}

	private static int number(CommandContext<CommandSourceStack> context) {
		return IntegerArgument.getInteger(context, NUMBER);
	}

	private static BlockLocation location(ServerPlayer player, BlockPos pos) {
		return new BlockLocation(RunController.dimensionOf(player), pos.getX(), pos.getY(), pos.getZ());
	}

	private static String variantName(CommandContext<CommandSourceStack> context) {
		return StringArgument.getString(context, VARIANT);
	}

	/** {@code Rails Variant caves}, spelled as it was created. */
	private static String variantLabel(CommandContext<CommandSourceStack> context, Room room) {
		String name = variantName(context);
		return room.displayName() + " Variant " + suggestedDungeon(context).flatMap(d -> d.variant(room, name))
				.map(Variant::name).orElse(name);
	}

	private static int saveVariant(CommandContext<CommandSourceStack> context, Room room) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		Variant saved = RoomController.saveVariant(context.getSource().getServer(), dungeon, room, variantName(context));
		confirm(context, Chat.about(dungeon.name(), room.displayName() + " Variant " + saved.name() + " saved ("
				+ saved.saved().size() + ")"));
		return 1;
	}

	private static int removeVariant(CommandContext<CommandSourceStack> context, Room room) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		Variant removed = RoomController.removeVariant(dungeon, room, variantName(context));
		confirm(context, Chat.about(dungeon.name(), room.displayName() + " Variant " + removed.name() + " removed"));
		return 1;
	}

	private static int removeRoom(CommandContext<CommandSourceStack> context, Room room) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		RoomController.remove(context.getSource().getServer(), dungeon, room);
		confirm(context, Chat.about(dungeon.name(), "Room " + room.displayName() + " removed"));
		return 1;
	}

	/** Clears the Room in the active Run. */
	private static int clearRoom(CommandContext<CommandSourceStack> context, Room room) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		RoomController.clearByAdmin(context.getSource().getServer(), dungeon, room);
		confirm(context, Chat.about(dungeon.name(), "Room " + room.displayName() + " cleared"));
		return 1;
	}

	private static RequiredArgumentBuilder<CommandSourceStack, String> dungeonArgument() {
		return Commands.argument(NAME, StringArgument.word()).suggests(DUNGEON_NAMES);
	}

	/** Turns a refused action ({@link DungeonException}) into a red chat message. */
	private static Command<CommandSourceStack> guard(Body body) {
		return context -> {
			try {
				return body.run(context);
			} catch (DungeonException e) {
				context.getSource().sendFailure(Chat.error(e.getMessage()));
				return 0;
			}
		};
	}

	private static Dungeons dungeons() {
		return DungeonsServer.get().dungeons();
	}

	private static Dungeon dungeon(CommandContext<CommandSourceStack> context) throws DungeonException {
		return dungeons().require(StringArgument.getString(context, NAME));
	}

	/** Confirms a change to the admin (and, like vanilla, to other ops and the server log). */
	private static void confirm(CommandContext<CommandSourceStack> context, Component message) {
		context.getSource().sendSuccess(() -> message, true);
	}

	private static int create(CommandContext<CommandSourceStack> context) throws DungeonException {
		DungeonsServer state = DungeonsServer.get();
		Dungeon dungeon = state.dungeons().create(StringArgument.getString(context, NAME));
		state.save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "created (closed)"));
		return 1;
	}

	/** Deletes the Dungeon and removes its lectern. Refused while a Run is active (Dungeons.delete). */
	private static int delete(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon removed = DungeonsServer.get().delete(StringArgument.getString(context, NAME));
		VariantPicksData picks = VariantPicksData.get(context.getSource().getServer());
		picks.picks().forget(removed.name());
		picks.setDirty();
		if (removed.board() != null) {
			DifficultyBoards.removeLectern(context.getSource().getServer(), removed.board());
		}
		BoardSigns.removed(context.getSource().getServer(), removed.name());
		StatsBoards.remove(context.getSource().getServer(), removed.name());
		confirm(context, Chat.about(removed.name(), "deleted"));
		return 1;
	}

	private static int list(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		List<Dungeon> all = DungeonsServer.get().dungeons().all();
		if (all.isEmpty()) {
			source.sendSuccess(() -> Chat.message("No Dungeons yet. Use /dungeon create <name>"), false);
			return 0;
		}
		source.sendSuccess(() -> Chat.message(all.size() + " Dungeon(s):"), false);
		for (Dungeon dungeon : all) {
			Component line = Component.literal("  ").append(Chat.dungeonName(dungeon.name()))
					.append(Component.literal(" - " + status(dungeon)));
			source.sendSuccess(() -> line, false);
		}
		return all.size();
	}

	private static int reload(CommandContext<CommandSourceStack> context) throws DungeonException {
		DungeonsServer.get().reloadConfig();
		confirm(context, Chat.message("Reloaded config/dungeons.json"));
		return 1;
	}

	private static int info(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		CommandSourceStack source = context.getSource();
		source.sendSuccess(() -> Chat.prefix().append(Chat.dungeonName(dungeon.name())), false);
		for (InfoLine line : DungeonInfo.describe(dungeon, remainingRunTicks(context, dungeon),
				DungeonsServer.get().config().rooms())) {
			source.sendSuccess(() -> Chat.infoLine(line), false);
		}
		PresentsData.ledger(source.getServer()).last(dungeon.name()).ifPresent(result -> source.sendSuccess(() ->
				Chat.infoLine(new InfoLine("Presents of the last Run", result.describe())), false));
		return 1;
	}

	private static String status(Dungeon dungeon) {
		if (DungeonsServer.get().runs().isLocked(dungeon.name())) {
			return "running";
		}
		return DungeonInfo.status(dungeon);
	}

	private static OptionalLong remainingRunTicks(CommandContext<CommandSourceStack> context, Dungeon dungeon) {
		long now = context.getSource().getServer().getTickCount();
		return DungeonsServer.get().runs().active(dungeon.name())
				.map(run -> OptionalLong.of(run.remainingTicks(now)))
				.orElse(OptionalLong.empty());
	}

	private static int open(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		dungeon.open(DungeonsServer.get().config().rooms());
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "opened"));
		return 1;
	}

	private static int close(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		dungeon.close();
		DungeonsServer.get().save(dungeon);
		boolean running = DungeonsServer.get().runs().isLocked(dungeon.name());
		confirm(context, Chat.about(dungeon.name(), running ? "closed (the active Run will finish)" : "closed"));
		return 1;
	}

	/** Toggles this admin's particle outlines of the Dungeon (only they see them). Needs a player. */
	private static int show(CommandContext<CommandSourceStack> context) throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		boolean on = ShowOutlines.toggle(context.getSource().getPlayerOrException(), dungeon);
		context.getSource().sendSuccess(() -> Chat.about(dungeon.name(), on
				? "showing outlines (Queue Zone green, Triggers yellow, spawn points red, Boss purple, Start blue, Exit white, Gates orange, checkpoints aqua, Slots pink, Variants dark aqua, their markers grey, the bridge's parts dark green, the maze's brown)"
				: "outlines hidden"), false);
		return on ? 1 : 0;
	}

	/** Ends the active Run as Cancelled (refused by the rules core if there is none). */
	private static int stop(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		RunController.stop(context.getSource().getServer(), dungeon.name());
		confirm(context, Chat.about(dungeon.name(), "Run cancelled"));
		return 1;
	}

	private static int setPoint(CommandContext<CommandSourceStack> context, String label,
			Setter<Point> setter) throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		ServerPlayer player = context.getSource().getPlayerOrException();
		Point point = pointOf(player);
		setter.set(dungeon, point);
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), label + " set at " + DungeonInfo.describe(point)));
		return 1;
	}

	private static int setCorner(CommandContext<CommandSourceStack> context, String label,
			Setter<BlockLocation> setter) throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		ServerPlayer player = context.getSource().getPlayerOrException();
		BlockPos pos = player.blockPosition();
		BlockLocation corner = new BlockLocation(RunController.dimensionOf(player), pos.getX(), pos.getY(), pos.getZ());
		setter.set(dungeon, corner);
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), label + " set at " + DungeonInfo.describe(corner)));
		return 1;
	}

	/** Places the lectern at the admin's position; a previous one is removed. */
	private static int board(CommandContext<CommandSourceStack> context) throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		ServerPlayer player = context.getSource().getPlayerOrException();
		BlockLocation block = DifficultyBoards.location(player.level(), player.blockPosition());
		Optional<BlockLocation> old = DungeonsServer.get().dungeons().placeBoard(dungeon, block);
		old.ifPresent(previous -> DifficultyBoards.removeLectern(context.getSource().getServer(), previous));
		DifficultyBoards.placeLectern(player);
		DungeonsServer.get().save(dungeon);
		BoardSigns.update(context.getSource().getServer(), dungeon);
		confirm(context, Chat.about(dungeon.name(), "Difficulty Board " + (old.isPresent() ? "moved to " : "placed at ")
				+ DungeonInfo.describe(block)));
		return 1;
	}

	private static int statsBoard(CommandContext<CommandSourceStack> context) throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		ServerPlayer player = context.getSource().getPlayerOrException();
		Optional<Point> old = StatsBoards.place(player, dungeon.name());
		confirm(context, Chat.about(dungeon.name(), "Statistics board " + (old.isPresent() ? "moved to " : "placed at ")
				+ DungeonInfo.describe(DifficultyBoards.location(player.level(), player.blockPosition()))));
		return 1;
	}

	private static int removeStatsBoard(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		if (StatsBoards.remove(context.getSource().getServer(), dungeon.name()).isEmpty()) {
			throw new DungeonException(dungeon.name() + " has no statistics board");
		}
		confirm(context, Chat.about(dungeon.name(), "Statistics board removed (its statistics are kept)"));
		return 1;
	}

	private static int setTime(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		dungeon.setBaseTimeMinutes(IntegerArgument.getInteger(context, "minutes"));
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "Base time set to " + dungeon.baseTimeMinutes() + " min"));
		return 1;
	}

	private static int setScheme(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		dungeon.setScheme(StringArgument.getString(context, SCHEME), DungeonsServer.get().config().schemes());
		DungeonsServer.get().save(dungeon);
		BoardSigns.update(context.getSource().getServer(), dungeon);
		confirm(context, Chat.about(dungeon.name(), "Colour scheme set to " + dungeon.scheme()));
		return 1;
	}

	private static int setDisplayName(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		String text = StringArgument.getString(context, DISPLAY_NAME);
		if (text.strip().equalsIgnoreCase(RESET)) {
			dungeon.resetDisplayName();
		} else {
			dungeon.setDisplayName(text);
		}
		DungeonsServer.get().save(dungeon);
		BoardSigns.update(context.getSource().getServer(), dungeon);
		confirm(context, Chat.about(dungeon.name(), dungeon.customDisplayName()
				.map(name -> "Display name set to " + name).orElse("Display name reset (players see " + dungeon.name() + ")")));
		return 1;
	}

	private static int setMaxPlayers(CommandContext<CommandSourceStack> context, OptionalInt max) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		dungeon.setMaxPlayers(max);
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(),
				"Max players set to " + (max.isPresent() ? Integer.toString(max.getAsInt()) : "none")));
		return 1;
	}

	private static Point pointOf(ServerPlayer player) {
		return new Point(RunController.dimensionOf(player), player.getX(), player.getY(), player.getZ(),
				player.getYRot(), player.getXRot());
	}

	@FunctionalInterface
	private interface TriggerCornerSetter {
		Trigger set(Dungeon dungeon, String trigger, BlockLocation corner) throws DungeonException;
	}

	private static int setTriggerCorner(CommandContext<CommandSourceStack> context, String corner,
			TriggerCornerSetter setter) throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		ServerPlayer player = context.getSource().getPlayerOrException();
		BlockPos pos = player.blockPosition();
		BlockLocation block = new BlockLocation(RunController.dimensionOf(player), pos.getX(), pos.getY(), pos.getZ());
		Trigger trigger = setter.set(dungeon, StringArgument.getString(context, TRIGGER), block);
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "Trigger " + trigger.name() + " " + corner + " set at "
				+ DungeonInfo.describe(block)));
		return 1;
	}

	private static int removeTrigger(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		Trigger removed = dungeon.removeTrigger(StringArgument.getString(context, TRIGGER));
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "Trigger " + removed.name() + " removed"));
		return 1;
	}

	/** Adds a spawn point at the admin's position. Any mob type; the Trigger may get its box later. */
	private static int addSpawnPoint(CommandContext<CommandSourceStack> context)
			throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		ServerPlayer player = context.getSource().getPlayerOrException();
		MinecraftServer server = context.getSource().getServer();
		SpawnPoint point = dungeon.addSpawnPoint(StringArgument.getString(context, TRIGGER),
				IdentifierArgument.getId(context, "type").toString(), IntegerArgument.getInteger(context, "count"),
				pointOf(player), id -> RunMobs.mobType(server, id).isPresent());
		DungeonsServer.get().save(dungeon);
		String text = "Spawn point #" + point.number() + " (" + DungeonInfo.mobName(point.type()) + " \u00d7 "
				+ point.baseCount() + ", Trigger " + point.trigger() + ") set at " + DungeonInfo.describe(point.position());
		confirm(context, Chat.about(dungeon.name(), text + stillNeedsCorners(dungeon, point.trigger())));
		return 1;
	}

	/** Sets or replaces the Boss point at the admin's position. */
	private static int setBossPoint(CommandContext<CommandSourceStack> context)
			throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		ServerPlayer player = context.getSource().getPlayerOrException();
		BossPoint boss = dungeon.setBossPoint(StringArgument.getString(context, TRIGGER), pointOf(player));
		DungeonsServer.get().save(dungeon);
		String text = "Boss point (Trigger " + boss.trigger() + ") set at " + DungeonInfo.describe(boss.position());
		confirm(context, Chat.about(dungeon.name(), text + stillNeedsCorners(dungeon, boss.trigger())));
		return 1;
	}

	/** {@code  - Trigger hall still needs pos1 and pos2} while the Trigger has no box, else empty. */
	private static String stillNeedsCorners(Dungeon dungeon, String trigger) {
		return dungeon.needsCorners(trigger) ? " - Trigger " + trigger + " still needs pos1 and pos2" : "";
	}

	private static int removeSpawnPoint(CommandContext<CommandSourceStack> context) throws DungeonException {
		Dungeon dungeon = dungeon(context);
		SpawnPoint removed = dungeon.removeSpawnPoint(IntegerArgument.getInteger(context, "number"));
		return confirmRemoved(context, dungeon, removed);
	}

	private static int removeNearestSpawnPoint(CommandContext<CommandSourceStack> context)
			throws CommandSyntaxException, DungeonException {
		Dungeon dungeon = dungeon(context);
		ServerPlayer player = context.getSource().getPlayerOrException();
		SpawnPoint removed = dungeon.removeSpawnPoint(dungeon.nearestSpawnPoint(pointOf(player)).number());
		return confirmRemoved(context, dungeon, removed);
	}

	private static int confirmRemoved(CommandContext<CommandSourceStack> context, Dungeon dungeon, SpawnPoint removed) {
		DungeonsServer.get().save(dungeon);
		confirm(context, Chat.about(dungeon.name(), "Spawn point #" + removed.number() + " ("
				+ DungeonInfo.mobName(removed.type()) + " \u00d7 " + removed.baseCount() + ") removed from "
				+ DungeonInfo.describe(removed.position())));
		return 1;
	}
}
