package se.metacraft.winter_dungeons.mc.board;

import se.metacraft.winter_dungeons.core.board.BoardSign;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.mixin.DisplayAccessor;
import se.metacraft.winter_dungeons.mc.mixin.TextDisplayAccessor;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.util.Look;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The floating text above each Difficulty Board and the written book on its lectern (SPEC.md section 13). What it
 * says and where is {@link BoardSign}. Exactly one tagged text display per Dungeon: the one remembered in
 * {@link DungeonsServer#boardSigns()}; any other tagged display that loads (left over from a move, a delete or a
 * crash) is removed. Everything is re-checked every second wherever the board's chunk is loaded, which also gives
 * boards made before this feature their sign and book.
 */
public final class BoardSigns {
	private static final int REFRESH_TICKS = 20;
	/** Displays to remove, found while their chunk was loading (removing them inside the load callback is unsafe). */
	private static final List<Entity> STALE = new ArrayList<>();

	private BoardSigns() {
	}

	public static void tick(MinecraftServer server) {
		if (!STALE.isEmpty()) {
			List<Entity> stale = List.copyOf(STALE);
			STALE.clear();
			stale.forEach(Entity::discard);
		}
		DungeonsServer state = DungeonsServer.current();
		if (state == null || server.getTickCount() % REFRESH_TICKS != 0) {
			return;
		}
		state.dungeons().all().forEach(dungeon -> update(server, dungeon));
	}

	/** Puts the sign and book in place (or refreshes text and colours) if the board's chunk is loaded. */
	public static void update(MinecraftServer server, Dungeon dungeon) {
		Optional<BoardSign> found = BoardSign.of(dungeon);
		if (found.isEmpty()) {
			return;
		}
		BoardSign sign = found.get();
		ServerLevel level = RunController.level(server, sign.dimension());
		BlockLocation board = dungeon.board();
		BlockPos pos = new BlockPos(board.x(), board.y(), board.z());
		if (level == null || !level.isLoaded(pos) || !level.areEntitiesLoaded(ChunkPos.pack(pos))) {
			return;
		}
		placeBook(level, pos, dungeon);
		Display.TextDisplay display = current(server, dungeon.name())
				.filter(d -> d.level() == level && sign.isAt(sign.dimension(), d.getX(), d.getY(), d.getZ()))
				.orElse(null);
		if (display == null) {
			current(server, dungeon.name()).ifPresent(Entity::discard);
			display = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, level);
			display.setPos(sign.x(), sign.y(), sign.z());
			BoardSign.tags(dungeon.name()).forEach(display::addTag);
			((DisplayAccessor) display).dungeons$setBillboardConstraints(Display.BillboardConstraints.CENTER);
			DungeonsServer.get().boardSigns().put(key(dungeon.name()), display.getUUID());
			level.addFreshEntity(display);
		}
		((TextDisplayAccessor) display).dungeons$setText(text(sign, Look.of(dungeon)));
	}

	/** After {@code delete}: the sign goes (one in an unloaded chunk goes when it loads). */
	public static void removed(MinecraftServer server, String dungeonName) {
		current(server, dungeonName).ifPresent(Entity::discard);
		DungeonsServer.get().boardSigns().remove(key(dungeonName));
	}

	/** A tagged display loading (chunk load, restart): keep it as the Dungeon's sign, or remove it as stale. */
	public static void onEntityLoad(Entity entity, ServerLevel level) {
		if (!(entity instanceof Display.TextDisplay display)) {
			return;
		}
		Optional<String> name = BoardSign.dungeonOf(display.entityTags());
		DungeonsServer state = DungeonsServer.current();
		if (name.isEmpty() || state == null) {
			return;
		}
		Optional<BoardSign> sign = state.dungeons().get(name.get()).flatMap(BoardSign::of);
		boolean inPlace = sign.isPresent()
				&& sign.get().isAt(RunController.dimensionOf(level), display.getX(), display.getY(), display.getZ());
		Map<String, UUID> signs = state.boardSigns();
		UUID known = signs.get(name.get());
		boolean otherIsLive = known != null && !known.equals(display.getUUID()) && live(level.getServer(), known);
		if (!inPlace || otherIsLive) {
			STALE.add(display);
		} else {
			signs.put(name.get(), display.getUUID());
		}
	}

	private static Optional<Display.TextDisplay> current(MinecraftServer server, String dungeonName) {
		UUID id = DungeonsServer.get().boardSigns().get(key(dungeonName));
		if (id == null) {
			return Optional.empty();
		}
		for (ServerLevel level : server.getAllLevels()) {
			if (level.getEntity(id) instanceof Display.TextDisplay display && !display.isRemoved()) {
				return Optional.of(display);
			}
		}
		return Optional.empty();
	}

	private static boolean live(MinecraftServer server, UUID id) {
		for (ServerLevel level : server.getAllLevels()) {
			Entity entity = level.getEntity(id);
			if (entity != null && !entity.isRemoved()) {
				return true;
			}
		}
		return false;
	}

	private static Component text(BoardSign sign, Look look) {
		MutableComponent text = Component.empty();
		for (int i = 0; i < sign.lines().size(); i++) {
			if (i > 0) {
				text.append("\n");
			}
			for (BoardSign.Part part : sign.lines().get(i)) {
				text.append(switch (part.role()) {
					case NAME -> look.name(part.text());
					case LABEL -> look.label(part.text());
					case VALUE -> look.value(part.text());
				});
			}
		}
		return text;
	}

	// ---- the book ----

	/** Puts the Dungeon's written book on its lectern (replacing any other book). */
	private static void placeBook(ServerLevel level, BlockPos pos, Dungeon dungeon) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof LecternBlock)
				|| !(level.getBlockEntity(pos) instanceof LecternBlockEntity lectern)) {
			return;
		}
		ItemStack book = book(dungeon);
		if (state.getValue(LecternBlock.HAS_BOOK) && ItemStack.isSameItemSameComponents(lectern.getBook(), book)) {
			return;
		}
		lectern.setBook(book);
		LecternBlock.resetBookState(null, level, pos, state, true);
	}

	private static ItemStack book(Dungeon dungeon) {
		ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
		book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
				Filterable.passThrough(BoardSign.bookTitle(dungeon)), BoardSign.BOOK_AUTHOR, 0,
				List.of(Filterable.passThrough(Component.literal(BoardSign.BOOK_PAGE))), true));
		return book;
	}

	/** Empties a board lectern before it is removed or broken, so the book never drops. */
	static void takeBook(ServerLevel level, BlockPos pos) {
		if (level.getBlockEntity(pos) instanceof LecternBlockEntity lectern) {
			lectern.clearContent();
		}
	}

	private static String key(String dungeonName) {
		return dungeonName.toLowerCase(java.util.Locale.ROOT);
	}
}
