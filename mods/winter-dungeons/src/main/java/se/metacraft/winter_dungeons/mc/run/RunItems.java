package se.metacraft.winter_dungeons.mc.run;

import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunItemFate;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ContainerComponent;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Run items (SPEC.md section 16): items that belong to one Run and one of its Rooms ({@link #mark}) and never leave
 * it. Who may hold one is {@link RunItemFate}; everybody's inventory is checked every second, on login, when falling
 * and when leaving. Lying on the ground they don't despawn and can't be destroyed.
 */
public final class RunItems {
	private static final String KEY = "dungeons_run_item";
	private static final String RUN = "run";
	private static final String ROOM = "room";
	private static final String TOOL = "tool";
	private static final int CHECK_TICKS = 20;

	/**
	 * Which Run and Room an item belongs to.
	 *
	 * @param tool a Run tool (the rail pickaxe): Participants keep it when they fall
	 */
	public record Mark(UUID run, Room room, boolean tool) {
		Mark(UUID run, Room room) {
			this(run, room, false);
		}
	}

	private RunItems() {
	}

	/** Makes the stack a Run item. */
	public static ItemStack mark(ItemStack stack, UUID run, Room room) {
		return mark(stack, run, room, false);
	}

	/** Makes the stack a Run tool: like a Run item, but a fallen Participant keeps it. */
	public static ItemStack markTool(ItemStack stack, UUID run, Room room) {
		return mark(stack, run, room, true);
	}

	private static ItemStack mark(ItemStack stack, UUID run, Room room, boolean tool) {
		CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
			CompoundTag tag = new CompoundTag();
			tag.putString(RUN, run.toString());
			tag.putString(ROOM, room.key());
			if (tool) {
				tag.putBoolean(TOOL, true);
			}
			data.put(KEY, tag);
		});
		return stack;
	}

	/** The Run and Room of a Run item, empty for any other item. */
	public static Optional<Mark> markOf(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null) {
			return Optional.empty();
		}
		return data.copyTag().getCompound(KEY).flatMap(tag -> tag.getString(ROOM).flatMap(Room::fromKey)
				.flatMap(room -> tag.getString(RUN).flatMap(RunItems::uuid)
						.map(run -> new Mark(run, room, tag.getBooleanOr(TOOL, false)))));
	}

	private static Optional<UUID> uuid(String text) {
		try {
			return Optional.of(UUID.fromString(text));
		} catch (IllegalArgumentException e) {
			return Optional.empty();
		}
	}

	/** Puts a Run item down at its Room's checkpoint (the Run's Start Point if it has no such Room). */
	public static void putAtCheckpoint(MinecraftServer server, Run run, Room room, ItemStack stack) {
		RunRooms rooms = DungeonsServer.get().runRooms().get(run.id());
		putAt(server, run, Optional.ofNullable(rooms).flatMap(r -> r.checkpoint(room)).orElse(run.start()), stack);
	}

	/** Puts a Run item down there, to be picked up straight away. */
	static void putAt(MinecraftServer server, Run run, Point at, ItemStack stack) {
		ServerLevel level = RunController.level(server, at.dimension());
		if (level == null) {
			DungeonsMod.LOGGER.error("Run {} of {}: can't return {}: dimension {} doesn't exist", run.id(),
					run.dungeonName(), stack, at.dimension());
			return;
		}
		ItemEntity item = new ItemEntity(level, at.x(), at.y() + 0.25, at.z(), stack, 0, 0, 0);
		item.setNoPickUpDelay();
		level.addFreshEntity(item); // onEntityLoad makes it last
	}

	/**
	 * A Participant fell or anybody is leaving: the Run items they hold appear at their Rooms' checkpoints, except
	 * ornaments given up in the maze, which lie in the middle of the maze's room they were in (user, 2026-12-12). Run
	 * tools stay with them.
	 */
	public static void giveUp(ServerPlayer player) {
		DungeonsServer state = DungeonsServer.current();
		if (state == null) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		Point where = RunController.positionOf(player);
		List<ItemStack> given = take(player, mark -> !mark.tool());
		if (player.containerMenu != player.inventoryMenu) {
			// Something may still lie in an open crafting table; closing puts it into the inventory.
			player.closeContainer();
			given.addAll(take(player, mark -> !mark.tool()));
		}
		given.forEach(stack -> settle(server, state, stack, Optional.of(where)));
	}

	/** Takes everything of this Run and Room that the player holds, Run tools too. */
	public static List<ItemStack> takeFrom(ServerPlayer player, UUID run, Room room) {
		return take(player, mark -> mark.run().equals(run) && mark.room() == room);
	}

	/** Takes what the player may not have: items of ended Runs are gone, others go back to their Room's checkpoint. */
	public static void check(ServerPlayer player) {
		DungeonsServer state = DungeonsServer.current();
		if (state == null) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		Optional<UUID> participantOf = state.runs().runOf(player.getUUID()).map(Run::id);
		Optional<UUID> livingIn = state.runs().runOf(player.getUUID())
				.filter(run -> Participants.status(server, run, player.getUUID()).living()).map(Run::id);
		take(player, mark -> fate(state, mark, livingIn, participantOf) != RunItemFate.KEEP)
				.forEach(stack -> settle(server, state, stack, Optional.empty()));
	}

	private static RunItemFate fate(DungeonsServer state, Mark mark, Optional<UUID> livingIn, Optional<UUID> participantOf) {
		return RunItemFate.of(mark.run(), state.runs()::isActive, isCleared(state, mark), mark.tool(), livingIn,
				participantOf);
	}

	private static boolean isCleared(DungeonsServer state, Mark mark) {
		RunRooms rooms = state.runRooms().get(mark.run());
		return rooms != null && rooms.isCleared(mark.room());
	}

	/**
	 * An item taken from somebody: gone if its Run is over or its Room cleared; ornaments given up in the maze go to
	 * the middle of the maze's room there; anything else back to its Room's checkpoint.
	 */
	private static void settle(MinecraftServer server, DungeonsServer state, ItemStack stack, Optional<Point> givenUpAt) {
		markOf(stack).filter(mark -> !isCleared(state, mark)).ifPresent(mark -> state.runs().all().stream()
				.filter(run -> run.id().equals(mark.run())).findFirst().ifPresent(run -> {
					Optional<Point> inMaze = mark.room() == Room.MAZE
							? givenUpAt.flatMap(at -> Optional.ofNullable(state.mazes().get(run.id()))
									.flatMap(maze -> maze.middleOfPieceAt(at)))
							: Optional.empty();
					inMaze.ifPresentOrElse(at -> putAt(server, run, at, stack),
							() -> putAtCheckpoint(server, run, mark.room(), stack));
				}));
	}

	/**
	 * A Room is cleared (user, 2026-12-12: after the village): its Run items and tools go from everyone online, the
	 * ground and the containers that are loaded. Offline Participants lose theirs when they log in.
	 */
	public static void roomCleared(MinecraftServer server, UUID run, Room room) {
		DungeonsServer state = DungeonsServer.get();
		Predicate<Mark> ofRoom = mark -> mark.run().equals(run) && mark.room() == room;
		server.getPlayerList().getPlayers().forEach(player -> take(player, ofRoom));
		for (ItemEntity item : List.copyOf(state.runItemsOnGround())) {
			if (markOf(item.getItem()).filter(ofRoom).isPresent()) {
				item.discard();
				state.runItemsOnGround().remove(item);
			}
		}
	}

	/** Takes this Run and Room's items out of a container, unless it still has loot to roll. */
	public static void takeOut(Container container, UUID run, Room room) {
		if (container instanceof net.minecraft.world.RandomizableContainer unopened && unopened.getLootTable() != null) {
			return; // looking inside would roll its loot
		}
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			if (markOf(container.getItem(slot)).filter(mark -> mark.run().equals(run) && mark.room() == room).isPresent()) {
				container.setItem(slot, ItemStack.EMPTY);
			}
		}
	}

	/** Takes matching Run items: inventory, armour, hands, crafting grid, cursor, ender chest, and inside bundles and boxes. */
	private static List<ItemStack> take(ServerPlayer player, Predicate<Mark> wanted) {
		List<ItemStack> taken = new ArrayList<>();
		take(player.getInventory(), wanted, taken);
		take(player.inventoryMenu.getCraftSlots(), wanted, taken);
		take(player.getEnderChestInventory(), wanted, taken);
		ItemStack carried = player.containerMenu.getCarried();
		ItemStack left = without(carried, wanted, taken);
		if (left != carried) {
			player.containerMenu.setCarried(left);
		}
		return taken;
	}

	private static void take(Container container, Predicate<Mark> wanted, List<ItemStack> taken) {
		for (int i = 0; i < container.getContainerSize(); i++) {
			ItemStack stack = container.getItem(i);
			ItemStack left = without(stack, wanted, taken);
			if (left != stack) {
				container.setItem(i, left);
			}
		}
	}

	/** The stack itself if it neither is nor holds a wanted Run item, otherwise what is left of it. */
	private static ItemStack without(ItemStack stack, Predicate<Mark> wanted, List<ItemStack> taken) {
		if (stack.isEmpty()) {
			return stack;
		}
		if (markOf(stack).filter(wanted).isPresent()) {
			taken.add(stack.copy());
			return ItemStack.EMPTY;
		}
		ItemStack left = withoutInside(stack, DataComponents.BUNDLE_CONTENTS, false, wanted, taken);
		return withoutInside(left, DataComponents.CONTAINER, true, wanted, taken);
	}

	private static <T extends ContainerComponent<T>> ItemStack withoutInside(ItemStack stack, DataComponentType<T> type,
			boolean keepSlots, Predicate<Mark> wanted, List<ItemStack> taken) {
		T contents = stack.get(type);
		if (contents == null) {
			return stack;
		}
		int before = taken.size();
		List<ItemStack> inside = contents.itemCopies().map(item -> without(item, wanted, taken))
				.filter(item -> keepSlots || !item.isEmpty()).toList();
		if (taken.size() == before) {
			return stack;
		}
		ItemStack left = stack.copy();
		left.set(type, contents.copyWithContents(inside.stream()));
		return left;
	}

	/** Every second: nobody keeps what isn't theirs, and what fell into the void comes back. */
	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % CHECK_TICKS != 0) {
			return;
		}
		DungeonsServer state = DungeonsServer.get();
		server.getPlayerList().getPlayers().forEach(RunItems::check);
		for (ItemEntity item : List.copyOf(state.runItemsOnGround())) {
			if (item.isRemoved()) {
				state.runItemsOnGround().remove(item);
			} else if (item.getY() < item.level().getMinY()) {
				ItemStack stack = item.getItem().copy();
				item.discard();
				settle(server, state, stack, Optional.empty());
			}
		}
	}

	/** A Run item on the ground (dropped, returned or its chunk loading): it lasts, or its Run is over and it goes. */
	public static void onEntityLoad(Entity entity, ServerLevel level) {
		DungeonsServer state = DungeonsServer.current();
		if (state == null || !(entity instanceof ItemEntity item)) {
			return;
		}
		markOf(item.getItem()).ifPresent(mark -> {
			if (state.runs().isActive(mark.run()) && !isCleared(state, mark)) {
				item.setUnlimitedLifetime();
				item.setPermanentlyInvulnerable(true);
				state.runItemsOnGround().add(item);
			} else {
				RunEntities.removeSoon(item);
			}
		});
	}

	/** The Run ended: its items go from everyone online and from the ground. Everything else follows when it loads. */
	public static void runEnded(MinecraftServer server, UUID run) {
		server.getPlayerList().getPlayers().forEach(RunItems::check);
		List<Entity> mine = new ArrayList<>();
		for (ServerLevel level : server.getAllLevels()) {
			for (Entity entity : level.getAllEntities()) {
				if (entity instanceof ItemEntity item
						&& markOf(item.getItem()).filter(mark -> mark.run().equals(run)).isPresent()) {
					mine.add(item);
				}
			}
		}
		mine.forEach(Entity::discard);
	}
}
