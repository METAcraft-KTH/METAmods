package se.metacraft.winter_dungeons.mc.board;

import se.metacraft.winter_dungeons.core.board.BoardMenu;
import se.metacraft.winter_dungeons.core.board.BoardUse;
import se.metacraft.winter_dungeons.core.board.DifficultyBoard;
import se.metacraft.winter_dungeons.core.board.DifficultyChange;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.sound.SoundCue;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.queue.CooldownsData;
import se.metacraft.winter_dungeons.mc.queue.QueueZones;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.Visitors;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import se.metacraft.winter_dungeons.mc.util.Look;
import se.metacraft.winter_dungeons.mc.util.Messages;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

/**
 * The Difficulty Board in the world (SPEC.md section 3): the lectern block, the chest menu it opens instead
 * of the book, and clicks on it. Who may use it and what a click does is decided by {@link DifficultyBoard};
 * what the menu shows by {@link BoardMenu}.
 */
public final class DifficultyBoards {
	private static final int REFRESH_TICKS = 20;

	private DifficultyBoards() {
	}

	public static void init() {
		UseBlockCallback.EVENT.register(DifficultyBoards::onUse);
		PlayerBlockBreakEvents.BEFORE.register(DifficultyBoards::allowBreak);
	}

	// ---- placing and removing the lectern ----

	/** Places a fresh lectern (BoardSigns adds the book) facing the admin, replacing whatever block is there. */
	public static void placeLectern(ServerPlayer admin) {
		BlockState lectern = Blocks.LECTERN.defaultBlockState()
				.setValue(LecternBlock.FACING, admin.getDirection().getOpposite());
		admin.level().setBlock(admin.blockPosition(), lectern, Block.UPDATE_ALL);
	}

	/** Removes the lectern at a former board location, if it is still a lectern. */
	public static void removeLectern(MinecraftServer server, BlockLocation board) {
		ServerLevel level = RunController.level(server, board.dimension());
		if (level == null) {
			return;
		}
		BlockPos pos = new BlockPos(board.x(), board.y(), board.z());
		if (level.getBlockState(pos).is(Blocks.LECTERN)) {
			BoardSigns.takeBook(level, pos);
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		}
	}

	public static BlockLocation location(Level level, BlockPos pos) {
		return new BlockLocation(RunController.dimensionOf(level), pos.getX(), pos.getY(), pos.getZ());
	}

	private static Optional<Dungeon> boardAt(Level level, BlockPos pos) {
		if (!level.getBlockState(pos).is(Blocks.LECTERN)) {
			return Optional.empty();
		}
		return DungeonsServer.get().dungeons().boardAt(location(level, pos));
	}

	/** Only ops (level 2) can break a board lectern; everyone else is told what it is. */
	private static boolean allowBreak(Level level, Player player, BlockPos pos, BlockState state,
			net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
		if (level.isClientSide()) {
			return true;
		}
		Optional<Dungeon> dungeon = boardAt(level, pos);
		if (dungeon.isEmpty()) {
			return true;
		}
		if (player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
			// The book is never a drop.
			if (level instanceof ServerLevel serverLevel) {
				BoardSigns.takeBook(serverLevel, pos);
			}
			return true;
		}
		if (player instanceof ServerPlayer serverPlayer) {
			serverPlayer.sendOverlayMessage(Messages.boardOwner(Look.of(dungeon.get())));
		}
		return false;
	}

	// ---- using the board ----

	/** Right-click on a board lectern: open the menu (or say why not) instead of the book. */
	private static InteractionResult onUse(Player player, Level level, net.minecraft.world.InteractionHand hand,
			net.minecraft.world.phys.BlockHitResult hit) {
		if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.PASS;
		}
		Optional<Dungeon> found = boardAt(level, hit.getBlockPos());
		if (found.isEmpty()) {
			return InteractionResult.PASS;
		}
		Dungeon dungeon = found.get();
		DifficultyBoard board = DungeonsServer.get().board(dungeon);
		Optional<DifficultyBoard.Refusal> refusal = board.refusal(dungeon, use(serverPlayer, dungeon));
		Optional<Run> run = DungeonsServer.get().runs().active(dungeon.name());
		if (run.isPresent() && refusal.filter(DifficultyBoard.Refusal.LOCKED::equals).isPresent()) {
			return spectate(serverPlayer, dungeon, board, run.get());
		}
		if (refusal.isPresent()) {
			serverPlayer.sendOverlayMessage(refused(serverPlayer, dungeon, refusal.get()));
			return InteractionResult.FAIL;
		}
		BoardMenu menu = menu(serverPlayer.level().getServer(), dungeon);
		serverPlayer.openMenu(new SimpleMenuProvider(
				(id, inventory, p) -> new Menu(id, inventory, dungeon.name(), menu),
				Look.of(dungeon).label(BoardMenu.TITLE_LABEL).append(Look.of(dungeon).dungeonName())));
		Sounds.play(serverPlayer, SoundMoment.BOARD_OPEN);
		return InteractionResult.SUCCESS;
	}

	/** While the Dungeon is locked its board lets others watch the Run, if the party allowed it. */
	private static InteractionResult spectate(ServerPlayer player, Dungeon dungeon, DifficultyBoard board, Run run) {
		if (!board.spectatorsAllowed()) {
			player.sendOverlayMessage(Messages.noSpectators(Look.of(dungeon)));
			return InteractionResult.FAIL;
		}
		if (player.isShiftKeyDown()) {
			return InteractionResult.FAIL; // sneaking is how to leave again
		}
		Visitors.start(player, run);
		return InteractionResult.SUCCESS;
	}

	/** Why the board can't be used; somebody cooling down isn't told to stand in the zone, but how long to wait. */
	private static Component refused(ServerPlayer player, Dungeon dungeon, DifficultyBoard.Refusal refusal) {
		long left = CooldownsData.ticksLeft(player.level().getServer(), dungeon, player);
		return left > 0 ? Messages.coolingDown(Look.of(dungeon), left) : Messages.boardRefusal(Look.of(dungeon), refusal);
	}

	private static BoardUse use(ServerPlayer player, Dungeon dungeon) {
		MinecraftServer server = player.level().getServer();
		boolean locked = DungeonsServer.get().runs().isLocked(dungeon.name());
		boolean inZone = QueueZones.countedPlayersIn(server, dungeon).contains(player);
		return new BoardUse(player.getName().getString(), locked, inZone);
	}

	private static BoardMenu menu(MinecraftServer server, Dungeon dungeon) {
		DungeonsServer state = DungeonsServer.get();
		List<String> names = QueueZones.countedPlayersIn(server, dungeon).stream()
				.map(p -> p.getName().getString()).toList();
		return BoardMenu.of(dungeon, state.selectedDifficulty(dungeon), state.board(dungeon).spectatorsAllowed(),
				state.config(), names);
	}

	/** A click in an open board menu. Nothing ever moves; a click on a wool chooses that difficulty. */
	private static void click(ServerPlayer player, String dungeonName, Difficulty difficulty) {
		MinecraftServer server = player.level().getServer();
		DungeonsServer state = DungeonsServer.get();
		Optional<Dungeon> found = state.dungeons().get(dungeonName);
		if (found.isEmpty()) {
			player.closeContainer();
			return;
		}
		Dungeon dungeon = found.get();
		DifficultyBoard board = state.board(dungeon);
		BoardUse use = use(player, dungeon);
		Optional<DifficultyBoard.Refusal> refusal = board.refusal(dungeon, use);
		if (refusal.isPresent()) {
			player.closeContainer();
			player.sendOverlayMessage(refused(player, dungeon, refusal.get()));
			return;
		}
		Optional<DifficultyChange> change = board.choose(dungeon, use, difficulty, state.countdown(dungeon),
				server.getTickCount());
		if (change.isEmpty()) {
			return;
		}
		Component message = Messages.difficultyChanged(Look.of(dungeon), change.get());
		List<ServerPlayer> zone = QueueZones.playersIn(server, dungeon);
		zone.forEach(p -> p.sendOverlayMessage(message));
		// Click + chime, higher for harder difficulties.
		Sounds.play(zone, SoundCue.difficulty(SoundMoment.DIFFICULTY_CLICK, difficulty));
		Sounds.play(zone, SoundCue.difficulty(SoundMoment.DIFFICULTY_CHIME, difficulty));
		refresh(server, dungeon);
		DungeonsMod.LOGGER.info("{} set the difficulty of {} to {}", use.playerName(), dungeon.name(),
				difficulty.displayName());
	}

	/** A click on the spectating toggle. */
	private static void toggleSpectators(ServerPlayer player, String dungeonName) {
		MinecraftServer server = player.level().getServer();
		DungeonsServer state = DungeonsServer.get();
		// Whoever may no longer use the board has their menu closed by tick.
		state.dungeons().get(dungeonName).ifPresent(dungeon -> {
			DifficultyBoard board = state.board(dungeon);
			BoardUse use = use(player, dungeon);
			if (!board.toggleSpectators(dungeon, use)) {
				return;
			}
			Component message = Messages.spectatorsChanged(Look.of(dungeon), use.playerName(), board.spectatorsAllowed());
			List<ServerPlayer> zone = QueueZones.playersIn(server, dungeon);
			zone.forEach(p -> p.sendSystemMessage(message));
			Sounds.play(zone, SoundMoment.DIFFICULTY_CLICK);
			refresh(server, dungeon);
		});
	}

	/** Keeps open menus current (players in the zone) and closes those whose player may no longer use them. */
	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % REFRESH_TICKS != 0) {
			return;
		}
		DungeonsServer state = DungeonsServer.get();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!(player.containerMenu instanceof Menu menu)) {
				continue;
			}
			Optional<Dungeon> dungeon = state.dungeons().get(menu.dungeonName);
			Optional<DifficultyBoard.Refusal> refusal = dungeon.flatMap(
					d -> state.board(d).refusal(d, use(player, d)));
			if (dungeon.isEmpty() || dungeon.get().board() == null) {
				player.closeContainer();
			} else if (refusal.isPresent()) {
				player.closeContainer();
				player.sendOverlayMessage(Messages.boardRefusal(Look.of(dungeon.get()), refusal.get()));
			} else {
				menu.show(menu(server, dungeon.get()));
			}
		}
	}

	private static void refresh(MinecraftServer server, Dungeon dungeon) {
		BoardMenu content = menu(server, dungeon);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.containerMenu instanceof Menu menu && menu.dungeonName.equalsIgnoreCase(dungeon.name())) {
				menu.show(content);
			}
		}
	}

	/** The 9x3 chest menu. Display only: every click is cancelled and the client resynced. */
	private static final class Menu extends ChestMenu {
		private final String dungeonName;
		private final SimpleContainer slots;
		private BoardMenu content;

		Menu(int containerId, Inventory inventory, String dungeonName, BoardMenu content) {
			this(containerId, inventory, dungeonName, content, new SimpleContainer(BoardMenu.SIZE));
		}

		private Menu(int containerId, Inventory inventory, String dungeonName, BoardMenu content,
				SimpleContainer slots) {
			super(MenuType.GENERIC_9x3, containerId, inventory, slots, BoardMenu.ROWS);
			this.dungeonName = dungeonName;
			this.slots = slots;
			show(content);
		}

		void show(BoardMenu content) {
			this.content = content;
			Look look = Look.of(dungeonName);
			for (int slot = 0; slot < BoardMenu.SIZE; slot++) {
				slots.setItem(slot, DisplayItems.pane());
			}
			for (BoardMenu.Option option : content.options()) {
				slots.setItem(option.slot(), DisplayItems.wool(look, option, content.extraPlayerNote()));
			}
			slots.setItem(BoardMenu.SPECTATORS_SLOT, DisplayItems.spectators(look, content.spectators()));
			slots.setItem(BoardMenu.INFO_SLOT, DisplayItems.book(look, content.info()));
		}

		@Override
		public void clicked(int slot, int button, ContainerInput input, Player player) {
			if (player instanceof ServerPlayer serverPlayer && input == ContainerInput.PICKUP
					&& slot >= 0 && slot < BoardMenu.SIZE) {
				Optional<Difficulty> difficulty = content.difficultyAt(slot);
				difficulty.ifPresent(d -> click(serverPlayer, dungeonName, d));
				if (slot == BoardMenu.SPECTATORS_SLOT) {
					toggleSpectators(serverPlayer, dungeonName);
				}
			}
			// The client already predicted a pick-up: put everything (slots and cursor) back.
			sendAllDataToRemote();
		}

		@Override
		public ItemStack quickMoveStack(Player player, int slot) {
			return ItemStack.EMPTY;
		}

		@Override
		public boolean stillValid(Player player) {
			return true;
		}
	}

	/** The menu's display items (prototype variant A). */
	private static final class DisplayItems {
		private DisplayItems() {
		}

		static ItemStack pane() {
			ItemStack stack = new ItemStack(Items.STAINED_GLASS_PANE.gray());
			stack.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(false, true, new LinkedHashSet<>()));
			return stack;
		}

		static ItemStack wool(Look look, BoardMenu.Option option, String extraPlayerNote) {
			Item item = DifficultyLook.of(option.difficulty()).wool();
			MutableComponent name = Messages.difficulty(option.difficulty()).withStyle(ChatFormatting.BOLD);
			if (option.selected()) {
				name = Component.empty().append(name)
						.append(Component.literal("  ✔ Selected").withStyle(ChatFormatting.GREEN));
			}
			List<Component> lore = new ArrayList<>();
			lore.add(stat(look, "Mob health   ", option.mobHealth()));
			lore.add(stat(look, "Mob damage   ", option.mobDamage()));
			lore.add(stat(look, "Mob count    ", option.mobCount())
					.append(Component.literal(" (" + extraPlayerNote + ")").withStyle(ChatFormatting.DARK_GRAY)));
			lore.add(stat(look, "Time limit   ", option.timeLimit()));
			lore.add(Component.empty());
			lore.add(option.selected()
					? Component.literal("Currently selected").withStyle(ChatFormatting.DARK_GRAY)
					: Component.literal("Click to select").withStyle(ChatFormatting.YELLOW)
							.append(Component.literal(" (restarts the countdown)").withStyle(ChatFormatting.DARK_GRAY)));
			ItemStack stack = display(look, item, name, lore);
			if (option.selected()) {
				stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			}
			return stack;
		}

		static ItemStack spectators(Look look, boolean allowed) {
			List<Component> lore = List.of(
					look.label(allowed ? "Others can watch your Run by" : "Nobody else can watch your Run."),
					look.label(allowed ? "right-clicking this board." : ""),
					Component.empty(),
					Component.literal("Click to turn " + (allowed ? "off" : "on")).withStyle(ChatFormatting.YELLOW));
			ItemStack stack = display(look, allowed ? Items.ENDER_EYE : Items.ENDER_PEARL,
					look.value("Spectating: ").append(Messages.onOff(allowed)).withStyle(ChatFormatting.BOLD), lore);
			stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, allowed);
			return stack;
		}

		static ItemStack book(Look look, BoardMenu.Info info) {
			List<Component> lore = new ArrayList<>();
			lore.add(look.label("Difficulty: ")
					.append(Messages.difficulty(info.selected())));
			int count = info.playersInZone().size();
			String max = info.maxPlayers().isPresent() ? "/" + info.maxPlayers().getAsInt() : "";
			lore.add(stat(look, "In Queue Zone: ", count + max)
					.append(Component.literal(info.maxPlayers().isPresent() ? "" : " (no max)")
							.withStyle(ChatFormatting.DARK_GRAY)));
			for (String player : info.playersInZone()) {
				lore.add(Component.literal(" • ").withStyle(ChatFormatting.DARK_GRAY)
						.append(look.value(player)));
			}
			lore.add(Component.empty());
			lore.add(look.label("Only armour, weapons and food"));
			lore.add(look.label("may be brought in."));
			return display(look, Items.BOOK, look.dungeonName().withStyle(ChatFormatting.BOLD), lore);
		}

		private static MutableComponent stat(Look look, String label, String value) {
			return look.label(label).append(look.value(value));
		}

		private static ItemStack display(Look look, Item item, Component name, List<Component> lore) {
			ItemStack stack = new ItemStack(item);
			stack.set(DataComponents.CUSTOM_NAME, plain(look, name));
			stack.set(DataComponents.LORE, new ItemLore(lore.stream().map(line -> plain(look, line)).toList()));
			return stack;
		}

		/** Custom names and lore are italic (and lore purple) by default; switch that off. */
		private static Component plain(Look look, Component text) {
			return Component.empty().withStyle(s -> s.withItalic(false).withColor(look.value())).append(text);
		}
	}
}
