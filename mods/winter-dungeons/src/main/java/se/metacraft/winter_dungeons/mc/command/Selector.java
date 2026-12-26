package se.metacraft.winter_dungeons.mc.command;

import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.setup.DungeonInfo;
import se.metacraft.winter_dungeons.core.setup.Selection;
import se.metacraft.winter_dungeons.core.setup.SetupOutline;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.util.Chat;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.function.BiFunction;

/**
 * The selector tool (SPEC.md section 17): an apple with which admins click two corners of a box. While it is held, only
 * they see the box and its size. {@code selection} in the setup commands takes it.
 */
public final class Selector {
	private static final String MARK = "dungeons_selector";
	/** How far away a block that is looked at may be, when no block is in reach. */
	private static final double REACH = 64;

	private Selector() {
	}

	/** Register first, so that clicks with it do nothing else. */
	public static void init() {
		AttackBlockCallback.EVENT.register((player, level, hand, pos, side) -> {
			if (!isUsing(player)) {
				return InteractionResult.PASS;
			}
			set((ServerPlayer) player, "pos1", pos, Selection::withPos1);
			return InteractionResult.SUCCESS_SERVER;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!isUsing(player)) {
				return InteractionResult.PASS;
			}
			if (hand == InteractionHand.MAIN_HAND) {
				rightClick((ServerPlayer) player, hit.getBlockPos());
			}
			return InteractionResult.SUCCESS_SERVER;
		});
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (!isUsing(player)) {
				return InteractionResult.PASS;
			}
			if (hand == InteractionHand.MAIN_HAND) {
				ServerPlayer admin = (ServerPlayer) player;
				HitResult hit = admin.pick(REACH, 1f, false);
				rightClick(admin, hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK
						? block.getBlockPos() : null);
			}
			return InteractionResult.SUCCESS_SERVER;
		});
	}

	/** Sneaking: where they stand, which may be in mid-air. */
	private static void rightClick(ServerPlayer admin, BlockPos block) {
		BlockPos pos = admin.isShiftKeyDown() ? admin.blockPosition() : block;
		if (pos != null) {
			set(admin, "pos2", pos, Selection::withPos2);
		}
	}

	private static boolean isUsing(Player player) {
		return player instanceof ServerPlayer admin && isSelector(admin.getMainHandItem()) && isAdmin(admin);
	}

	private static boolean isAdmin(ServerPlayer player) {
		return player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	private static boolean isSelector(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return stack.is(Items.APPLE) && data != null && data.copyTag().contains(MARK);
	}

	static ItemStack tool() {
		ItemStack stack = new ItemStack(Items.APPLE);
		CompoundTag mark = new CompoundTag();
		mark.putBoolean(MARK, true);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(mark));
		stack.set(DataComponents.ITEM_NAME, Component.literal("Dungeon Selector").withStyle(ChatFormatting.GOLD));
		stack.set(DataComponents.LORE, new ItemLore(List.of(line("Left-click a block: pos1"), line("Right-click a block: pos2"),
				line("Sneak + right-click: pos2 where you are"))));
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		// It can't be eaten.
		stack.remove(DataComponents.FOOD);
		stack.remove(DataComponents.CONSUMABLE);
		return stack;
	}

	private static Component line(String text) {
		return Component.literal(text).withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY));
	}

	static Selection of(ServerPlayer admin) {
		return DungeonsServer.get().selections().getOrDefault(admin.getUUID(), Selection.NONE);
	}

	static void set(ServerPlayer admin, Selection selection) {
		DungeonsServer.get().selections().put(admin.getUUID(), selection);
		show(admin, selection);
	}

	/** Says so once, however often the same block is clicked. */
	static void set(ServerPlayer admin, String corner, BlockPos pos, BiFunction<Selection, BlockLocation, Selection> change) {
		BlockLocation at = new BlockLocation(RunController.dimensionOf(admin), pos.getX(), pos.getY(), pos.getZ());
		Selection changed = change.apply(of(admin), at);
		if (!changed.equals(of(admin))) {
			set(admin, changed);
			admin.sendSystemMessage(Chat.message(corner + " set at " + DungeonInfo.describe(at) + " · " + changed.describe()));
		}
	}

	/** {@code ServerPlayerEvents.LEAVE}. */
	public static void onLeave(ServerPlayer player) {
		DungeonsServer state = DungeonsServer.current();
		if (state != null) {
			state.selections().remove(player.getUUID());
		}
	}

	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % ShowOutlines.REFRESH_TICKS != 0) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (isUsing(player)) {
				show(player, of(player));
			}
		}
	}

	private static void show(ServerPlayer admin, Selection selection) {
		ShowOutlines.sendSelection(admin, SetupOutline.selection(selection));
		// Participants already have the Run timer there.
		if (admin.getAttached(RunController.PARTICIPANT) == null) {
			admin.sendOverlayMessage(Component.literal("Selected: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(selection.describe()).withStyle(ChatFormatting.WHITE)));
		}
	}
}
