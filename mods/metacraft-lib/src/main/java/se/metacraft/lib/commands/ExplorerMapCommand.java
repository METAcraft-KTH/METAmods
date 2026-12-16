package se.metacraft.lib.commands;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.coordinates.ColumnPosArgument;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import se.metacraft.lib.METAcraftLib;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public class ExplorerMapCommand {

	private static final DynamicCommandExceptionType INVALID_MAP_DECORATION_TYPE = new DynamicCommandExceptionType(
			o -> Component.literal( o + " is not a valid map decoration type!")
	);

	private static final SuggestionProvider<CommandSourceStack> MAP_DECORATION_TYPES = SuggestionProviders.serverOnly(
		(server, ctx, builder) -> {
			return SuggestionContext.suggest(
				BuiltInRegistries.MAP_DECORATION_TYPE.keySet().stream().map(
					id -> id.getNamespace().equals("minecraft") ? id.getPath() : id.toString()
				), builder
			);
		}
	);

	public static void register(
			CommandDispatcher<CommandSourceStack> dispatcher,
			CommandBuildContext registryAccess
	) {
		dispatcher.register(
				literal("explorer-map").requires(PermissionPredicates.require(METAcraftLib.getID("explorer-map"), PermissionLevel.GAMEMASTERS)).then(
						literal("create").requires(PermissionPredicates.require(METAcraftLib.getID("explorer-map.create"), PermissionLevel.GAMEMASTERS)).then(
								argument("target", ColumnPosArgument.columnPos()).then(
										mapDecorationType("decoration").executes(ctx -> {
											return createMap(
													ctx, ColumnPosArgument.getColumnPos(ctx, "target"),
													getMapDecorationType(ctx, "decoration"), (byte) 2, true, true,
													true, "+"
											);
										}).then(
												argument("scale", IntegerArgument.integer(0, 4)).executes(ctx -> {
													return createMap(
															ctx, ColumnPosArgument.getColumnPos(ctx, "target"),
															getMapDecorationType(ctx, "decoration"),
															(byte) IntegerArgument.getInteger(ctx, "scale"),
															true, true, true, "+"
													);
												}).then(
														argument("draw-biomes", BooleanArgument.bool()).executes(ctx -> {
															return createMap(
																	ctx, ColumnPosArgument.getColumnPos(ctx, "target"),
																	getMapDecorationType(ctx, "decoration"),
																	(byte) IntegerArgument.getInteger(ctx, "scale"),
																	BooleanArgument.getBool(ctx, "draw-biomes"),
																	true, true, "+"
															);
														}).then(
																argument("show-icons", BooleanArgument.bool()).executes(ctx -> {
																	return createMap(
																			ctx, ColumnPosArgument.getColumnPos(ctx, "target"),
																			getMapDecorationType(ctx, "decoration"),
																			(byte) IntegerArgument.getInteger(ctx, "scale"),
																			BooleanArgument.getBool(ctx, "draw-biomes"),
																			BooleanArgument.getBool(ctx, "show-icons"),
																			true, "+"
																	);
																}).then(
																		argument("unlimited-tracking", BooleanArgument.bool()).executes(ctx -> {
																			return createMap(
																					ctx, ColumnPosArgument.getColumnPos(ctx, "target"),
																					getMapDecorationType(ctx, "decoration"),
																					(byte) IntegerArgument.getInteger(ctx, "scale"),
																					BooleanArgument.getBool(ctx, "draw-biomes"),
																					BooleanArgument.getBool(ctx, "show-icons"),
																					BooleanArgument.getBool(ctx, "unlimited-tracking"), "+"
																			);
																		}).then(
																				argument("id", StringArgument.string()).executes(ctx -> {
																					return createMap(
																							ctx, ColumnPosArgument.getColumnPos(ctx, "target"),
																							getMapDecorationType(ctx, "decoration"),
																							(byte) IntegerArgument.getInteger(ctx, "scale"),
																							BooleanArgument.getBool(ctx, "draw-biomes"),
																							BooleanArgument.getBool(ctx, "show-icons"),
																							BooleanArgument.getBool(ctx, "unlimited-tracking"),
																							StringArgument.getString(ctx, "id")
																					);
																				})
																		)
																)
														)
												)
										)
								)
						)
				).then(
						literal("add").then(
								argument("target", ColumnPosArgument.columnPos()).then(
										mapDecorationType("decoration").executes(ctx -> {
											return addToMap(
													ctx, ctx.getSource().getPlayerOrException().getMainHandItem(),
													ColumnPosArgument.getColumnPos(ctx, "target"),
													getMapDecorationType(ctx, "decoration")
											);
										})
								)
						)
				)
		);
	}

	private static ArgumentBuilder<CommandSourceStack, ?> mapDecorationType(String name) {
		return argument(name, IdentifierArgument.id()).suggests(MAP_DECORATION_TYPES);
	}

	private static Holder<MapDecorationType> getMapDecorationType(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
		var id = IdentifierArgument.getId(ctx, name);
		return BuiltInRegistries.MAP_DECORATION_TYPE.get(id).orElseThrow(
				() -> INVALID_MAP_DECORATION_TYPE.create(id)
		);
	}
	private static int addToMap(
			CommandContext<CommandSourceStack> ctx, ItemStack stack,
			ColumnPos pos, Holder<MapDecorationType> symbol
	) {
		String toInsert = "+";
		if (stack.has(DataComponents.MAP_DECORATIONS)) {
			var decorations = stack.get(DataComponents.MAP_DECORATIONS);
			while (decorations.decorations().containsKey(toInsert)) {
				toInsert += "+";
			}
		}
		return addToMap(ctx, stack, pos, symbol, toInsert);
	}


	private static int addToMap(
			CommandContext<CommandSourceStack> ctx, ItemStack stack,
			ColumnPos pos, Holder<MapDecorationType> symbol, String id
	) {
		if (!stack.is(Items.FILLED_MAP)) {
			ctx.getSource().sendFailure(Component.literal("Not a map!"));
			return 0;
		}
		MapItemSavedData.addTargetDecoration(stack, new BlockPos(pos.x(), 0, pos.z()), id, symbol);
		return 1;
	}

	private static int createMap(
			CommandContext<CommandSourceStack> ctx, ColumnPos pos, Holder<MapDecorationType> symbol,
			byte scale, boolean drawBiomes, boolean showIcons, boolean unlimitedTracking, String id
	) throws CommandSyntaxException {
		var player = ctx.getSource().getPlayerOrException();

		ctx.getSource().getServer().execute(() -> {
			ItemStack map = MapItem.create(ctx.getSource().getLevel(), pos.x(), pos.z(), scale, showIcons, unlimitedTracking);
			if (drawBiomes) {
				MapItem.renderBiomePreviewMap(ctx.getSource().getLevel(), map);
			}
			MapItemSavedData.addTargetDecoration(map, new BlockPos(pos.x(), 0, pos.z()), id, symbol);
			if (!player.getInventory().add(map) && !map.isEmpty()) {
				var item = player.drop(map, false, Prediction.SERVER_ONLY);
				if (item != null) {
					item.setNoPickUpDelay();
					item.setTarget(player.getUUID());
				}
			}
			player.sendSystemMessage(Component.literal("If the map is empty, drop it on the ground and pick it up again."), true);
		});

		return 1;
	}

}
