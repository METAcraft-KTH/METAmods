package se.metacraft.winter_dungeons.mc.rails;

import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.geometry.HiddenSpots;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.ReachableSpots;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.rails.RailShape;
import se.metacraft.winter_dungeons.core.rails.RailsConfig;
import se.metacraft.winter_dungeons.core.rails.RailsMarkers;
import se.metacraft.winter_dungeons.core.rails.RailsPlan;
import se.metacraft.winter_dungeons.core.rails.RailsRun;
import se.metacraft.winter_dungeons.core.rails.TrackBed;
import se.metacraft.winter_dungeons.core.room.PlacedVariant;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomParty;
import se.metacraft.winter_dungeons.core.room.VariantMarkers;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.core.score.RunScore;
import se.metacraft.winter_dungeons.core.sound.SoundCue;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.core.util.Clock;
import se.metacraft.winter_dungeons.core.util.Throttle;
import se.metacraft.winter_dungeons.core.village.VillageDesign;
import se.metacraft.winter_dungeons.core.village.VillagePlan;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.room.AreaBuild;
import se.metacraft.winter_dungeons.mc.room.AreaSnapshot;
import se.metacraft.winter_dungeons.mc.room.RoomController;
import se.metacraft.winter_dungeons.mc.room.RoomGround;
import se.metacraft.winter_dungeons.mc.run.Participants;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.RunEntities;
import se.metacraft.winter_dungeons.mc.run.RunItems;
import se.metacraft.winter_dungeons.mc.run.RunJournalData;
import se.metacraft.winter_dungeons.mc.run.RunScores;
import se.metacraft.winter_dungeons.mc.run.StoryTeller;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import se.metacraft.winter_dungeons.mc.util.Look;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.advancements.predicates.BlockPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Util;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.AdventureModePredicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Room 1 in one Run (SPEC.md sections 16 and 18; rules in {@link RailsRun}): the chests hidden in the village, the rails
 * players lay anywhere in the area (and break again with the pickaxe), the powered rails at the cart's stops, and the cart.
 */
public final class Rails {
	private static final int KEEP_TICKS = 20;
	/** One click on the cart mustn't count several times. */
	private static final int TURN_TICKS = 10;
	private static final int STACK = 64;
	/** One explosion per this many blocks of the Gate. */
	private static final int BLAST_STEP = 3;
	private static final double LOWER_AT_GATE = 0.8;
	/** The command that sends the cart back to its start, for anybody. */
	static final String RESET_COMMAND = "dungeoncart reset";
	/** How long the cart stands stuck before the party is offered to send it back; how often that is offered at most. */
	private static final int STUCK_TICKS = 60;
	private static final int OFFER_TICKS = 400;
	private static final int RESET_TICKS = 40;
	/** How much more hidden a spot in a house, or another piece of the village, counts. */
	private static final int IN_HOUSE = 8;
	private static final int IN_PIECE = 2;
	/** Spots out in the open count as in parts of this size, for spreading chests out. */
	private static final int OUTSIDE_PART = 12;
	/** No chest this near a stop. */
	private static final double STOP_ROOM = 3;

	private final Run run;
	private final PlacedVariant variant;
	private final Random random = new Random();
	/** {@code null} until the Slot's chunks are loaded and everything is set up. */
	private RailsRun rules;
	private RailsCart cart;
	private Component name;
	private final Throttle<UUID> turned = new Throttle<>(TURN_TICKS);
	private int stuckTicks;
	private long lastOffer = Long.MIN_VALUE / 2;
	private long lastReset = Long.MIN_VALUE / 2;
	/** What the stops lie on, which nothing may take away. */
	private final Map<BlockPos, BlockState> bed = new LinkedHashMap<>();
	/** The stops' powered rails. */
	private final Set<BlockPos> powered = new HashSet<>();
	/** Where rails were laid that the Variant doesn't have. */
	private final Set<BlockPos> laid = new HashSet<>();
	/** Every chest or barrel with rails; {@code placedChests} are those the mod put there. */
	private final Set<BlockPos> chests = new HashSet<>();
	private final Set<BlockPos> placedChests = new HashSet<>();

	/**
	 * What takes long to find out about the area, so off the server thread.
	 *
	 * @param ways   see {@link #ways}
	 * @param spots  what can be walked to
	 * @param hidden see {@link #chestPlaces}
	 */
	private record Survey(int[][] ways, ReachableSpots spots, List<Cell> hidden) {
	}

	/** {@code null} until the Slot's chunks were loaded. */
	private CompletableFuture<Survey> survey;
	/** Where presents can lie; {@code null} until the chests are there. */
	private CompletableFuture<ReachableSpots> presentSpots;

	private Rails(Run run, PlacedVariant variant) {
		this.run = run;
		this.variant = variant;
	}

	/** Rails come up only with the Run's pickaxe (user, 2026-12-12: no sneak + right-click any more). */
	public static void init() {
		// The Run's pickaxe may break rails (can_break): the rail comes back as a Run rail, never as a drop.
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) ->
				!(player instanceof ServerPlayer user) || !(state.getBlock() instanceof BaseRailBlock)
						|| of(user).map(rails -> rails.breakRail(user, pos)).orElse(true));
	}

	/** At Run start, once the Run's Variant is known: every Participant gets the pickaxe for rails. */
	public static void start(MinecraftServer server, Run run, RunRooms rooms) {
		rooms.variant(Room.RAILS).ifPresent(variant -> {
			Rails rails = new Rails(run, variant);
			DungeonsServer.get().rails().put(run.id(), rails);
			ServerLevel level = rails.level(server);
			if (level != null) {
				rails.keepLoaded(level);
			}
			for (ServerPlayer player : Participants.online(server, run)) {
				ItemStack pickaxe = rails.pickaxe();
				if (!player.getInventory().add(pickaxe)) {
					player.level().addFreshEntity(new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(),
							pickaxe));
				}
			}
		});
	}

	/**
	 * The village is done (user, 2026-12-12): the rails nobody laid and the pickaxes go, from the chests too (players'
	 * and the ground's go in {@code RunItems.roomCleared}). The track that was laid stays until the Run ends.
	 */
	public static void cleared(MinecraftServer server, Run run) {
		Rails rails = DungeonsServer.get().rails().get(run.id());
		ServerLevel level = rails == null ? null : rails.level(server);
		if (level != null) {
			rails.emptyContainers(level);
		}
	}

	/** Everything the Run laid or put into the Slot goes; before {@code RunItems.runEnded}. */
	public static void runEnded(MinecraftServer server, Run run) {
		Rails rails = DungeonsServer.get().rails().remove(run.id());
		ServerLevel level = rails == null ? null : rails.level(server);
		if (level != null) {
			rails.cleanUp(level);
		}
	}

	/** Call once per server tick. */
	public static void tick(MinecraftServer server) {
		for (Rails rails : List.copyOf(DungeonsServer.get().rails().values())) {
			RunRooms rooms = DungeonsServer.get().runRooms().get(rails.run.id());
			ServerLevel level = rails.level(server);
			if (rooms != null && level != null) {
				rails.tick(server, level, rooms);
			}
		}
	}

	private void tick(MinecraftServer server, ServerLevel level, RunRooms rooms) {
		if (server.getTickCount() % KEEP_TICKS == 0) {
			keepLoaded(level);
			keepBed(level);
		}
		if (rooms.isCleared(Room.RAILS)) {
			removeCart(level);
			return;
		}
		if (rules == null) {
			if (!AreaBuild.isLoaded(level, variant.slot())) {
				return;
			}
			if (survey == null) {
				survey = survey(level);
			}
			if (!survey.isDone()) {
				return;
			}
			setUp(level, survey.join());
		}
		keepPowered(level);
		RailsRun.Step step = rules.tick(track(level));
		if (step.reachedGate()) {
			blowUpGate(server, level, rooms);
			return;
		}
		if (step.returned()) {
			puff(level);
		}
		watchForStuck(server, step.returned());
		showCart(level);
		if (step.returned()) {
			puff(level);
			sound(level, SoundMoment.RAILS_RETURNED);
		}
		step.station().ifPresent(station -> {
			sound(level, SoundMoment.RAILS_STATION);
			level.sendParticles(ParticleTypes.FLAME, rules.x(), rules.y() + 0.8, rules.z(), 20, 0.3, 0.2, 0.3, 0.02);
		});
	}

	// ---- setting up ----

	private CompletableFuture<Survey> survey(ServerLevel level) {
		DungeonsServer state = DungeonsServer.get();
		RunRooms rooms = state.runRooms().get(run.id());
		List<VillagePlan.Placed> village = rooms == null ? List.of() : rooms.village();
		int count = state.config().rooms().party(run.participants().size()).chests() / 2 + 1;
		double spacing = state.config().rooms().rails().chestSpacing();
		AreaSnapshot blocks = new AreaSnapshot(level, variant.slot());
		return CompletableFuture.supplyAsync(() -> {
			List<Cell> stops = stops(variant.markers());
			ReachableSpots spots = spots(blocks, variant.slot(), variant.markers());
			return new Survey(ways(blocks, variant.slot(), stops), spots, chestPlaces(spots,
					new RoomGround(blocks, variant.slot()), stops, village, count, spacing, blocks));
		}, Util.backgroundExecutor());
	}

	private void setUp(ServerLevel level, Survey survey) {
		DungeonsServer state = DungeonsServer.get();
		RailsConfig config = state.config().rooms().rails();
		RoomParty party = state.config().rooms().party(run.participants().size());
		VariantMarkers markers = variant.markers();
		List<Cell> stops = stops(markers);

		RailsPlan.Routes routes = RailsPlan.routes(survey.ways(), config.fuel(run.difficulty()), config.rails());
		if (!routes.reachesGate()) {
			// Without a way the Room can only be cleared by an admin.
			RunController.warnOps(level.getServer(), run.dungeonName() + ": Rails Variant " + variant.name()
					+ " has no way over the track bed from the cart start to the gate end (any more) - the Room can't be"
					+ " finished");
		}

		for (Cell stop : stops) {
			BlockPos at = RoomGround.pos(stop);
			bed.put(at.below(), level.getBlockState(at.below()));
			BlockState there = level.getBlockState(at);
			if (there.isAir() || there.canBeReplaced() && there.getFluidState().isEmpty() || there.is(Blocks.RAIL)) {
				laid.add(at);
				level.setBlock(at, Blocks.POWERED_RAIL.defaultBlockState(), Block.UPDATE_ALL);
			}
			powered.add(at);
		}
		keepPowered(level);
		rules = new RailsRun(stops.getFirst(), RailsMarkers.facing(markers), stops.subList(1, stops.size() - 1),
				stops.getLast(), routes.fuel(), config.cartSpeed() / Clock.ticks(1),
				(int) Clock.ticks(config.returnSeconds()));

		int rails = routes.rails();
		// The village's own chests and barrels, and hidden chests of the mod's: some of them, far apart, get the rails;
		// the others stay empty (user, 2026-12-11).
		List<BlockPos> containers = villageContainers(level);
		List<BlockPos> candidates = new ArrayList<>(containers);
		survey.hidden().forEach(cell -> candidates.add(RoomGround.pos(cell)));
		// Those in houses first, in a random order; the ones out in the village only when there aren't enough.
		RunRooms rooms = DungeonsServer.get().runRooms().get(run.id());
		List<VillagePlan.Placed> village = rooms == null ? List.of() : rooms.village();
		java.util.Collections.shuffle(candidates, random);
		candidates.sort(java.util.Comparator.comparingInt((BlockPos pos) -> inHouse(village, RoomGround.cell(pos)) ? 0 : 1));
		// As many chests as the party's row says (user, 2026-12-11: a few rails in each of many chests was too many chests).
		int wanted = party.chests();
		List<BlockPos> places = spread(candidates, wanted, config.chestSpacing());
		if (places.size() < wanted) {
			DungeonsMod.LOGGER.warn("Run {} of {}: Rails have room for only {} of {} chest(s)", run.id(),
					run.dungeonName(), places.size(), wanted);
		}
		List<Integer> shares = RailsPlan.share(rails, places.size());
		for (int i = 0; i < shares.size(); i++) {
			BlockPos place = places.get(i);
			if (containers.contains(place)) {
				fill(level, place, shares.get(i));
			} else {
				putChest(level, survey.spots(), RoomGround.cell(place), shares.get(i));
			}
		}
		if (places.isEmpty()) {
			stacks(rails).forEach(stack -> RunItems.putAtCheckpoint(level.getServer(), run, Room.RAILS, stack));
		}
		DungeonsMod.LOGGER.info("Run {} of {}: Rails set up, {} stop(s), fuel {}, {} rail(s) in {} chest(s)", run.id(),
				run.dungeonName(), stops.size(), routes.fuel(), rails, shares.size());
	}

	/**
	 * Where the chests go: hidden in the village (user, 2026-12-11), preferably inside its houses, never where they
	 * would close a way, and not by the cart's stops.
	 */
	private List<Cell> chestPlaces(ReachableSpots spots, RoomGround ground, List<Cell> stops,
			List<VillagePlan.Placed> village, int count, double spacing, BlockGetter level) {
		HiddenSpots.Places places = new HiddenSpots.Places() {
			@Override
			public Object cellOf(Cell spot) {
				for (int i = 0; i < village.size(); i++) {
					if (village.get(i).covers(spot.x(), spot.z())) {
						return i;
					}
				}
				return "outside " + Math.floorDiv(spot.x(), OUTSIDE_PART) + " " + Math.floorDiv(spot.z(), OUTSIDE_PART);
			}

			@Override
			public int bonus(Cell spot) {
				return village.stream().filter(piece -> piece.covers(spot.x(), spot.z()))
						.mapToInt(piece -> piece.piece().type() == VillageDesign.Type.HOUSE ? IN_HOUSE : IN_PIECE)
						.findFirst().orElse(0);
			}
		};
		// Inside houses only (user, 2026-12-11: chests out in the open were too easy to spot); anywhere hidden if there
		// is no village.
		boolean houses = village.stream().anyMatch(piece -> piece.piece().type() == VillageDesign.Type.HOUSE);
		List<Cell> chosen = HiddenSpots.choose(spots, ground, places, count, spacing,
				spot -> stops.stream().allMatch(stop -> stop.distanceTo(spot) > STOP_ROOM)
						&& (!houses || inHouse(village, spot))
						&& level.getBlockState(RoomGround.pos(spot)).isAir(), random);
		return new ArrayList<>(chosen);
	}

	private static boolean inHouse(List<VillagePlan.Placed> village, Cell spot) {
		return village.stream().anyMatch(piece -> piece.piece().type() == VillageDesign.Type.HOUSE
				&& piece.covers(spot.x(), spot.z()));
	}

	/** The chests and barrels the village's pieces brought with them. */
	private List<BlockPos> villageContainers(ServerLevel level) {
		RunRooms rooms = DungeonsServer.get().runRooms().get(run.id());
		List<BlockPos> found = new ArrayList<>();
		if (rooms == null) {
			return found;
		}
		for (VillagePlan.Placed piece : rooms.village()) {
			for (BlockPos pos : BlockPos.betweenClosed(piece.x(), piece.groundY() - 1, piece.z(), piece.maxX(),
					piece.groundY() + piece.piece().sizeY(), piece.maxZ())) {
				BlockState state = level.getBlockState(pos);
				if ((state.getBlock() instanceof ChestBlock || state.getBlock() instanceof BarrelBlock)
						&& level.getBlockEntity(pos) instanceof Container) {
					found.add(pos.immutable());
				}
			}
		}
		return found;
	}

	/** Up to {@code count} of the places, as far apart as can be: at least {@code spacing}, closer if need be. */
	private List<BlockPos> spread(List<BlockPos> candidates, int count, double spacing) {
		// In the order given: those in houses come first.
		List<BlockPos> order = new ArrayList<>(candidates);
		for (double apart = Math.max(spacing, 1); ; apart /= 2) {
			List<BlockPos> chosen = new ArrayList<>();
			for (BlockPos pos : order) {
				final double least = apart;
				if (chosen.size() < count && chosen.stream().allMatch(other -> other.distSqr(pos) >= least * least)) {
					chosen.add(pos);
				}
			}
			if (chosen.size() >= Math.min(count, order.size()) || apart < 1) {
				return chosen;
			}
		}
	}

	/** Rails into a chest or barrel of the village, in its empty slots. */
	private void fill(ServerLevel level, BlockPos pos, int rails) {
		if (!(level.getBlockEntity(pos) instanceof Container container)) {
			return;
		}
		chests.add(pos);
		int slot = 0;
		for (ItemStack stack : stacks(rails)) {
			while (slot < container.getContainerSize() && !container.getItem(slot).isEmpty()) {
				slot++;
			}
			if (slot >= container.getContainerSize()) {
				RunItems.putAtCheckpoint(level.getServer(), run, Room.RAILS, stack);
				continue;
			}
			container.setItem(slot++, stack);
		}
		container.setChanged();
	}

	/**
	 * Where presents can lie, once the chests are there (none come if an admin has cleared the Room before) and the
	 * search, off the server thread, is done. Call every tick until then.
	 */
	public Optional<ReachableSpots> presentSpots(MinecraftServer server, RunRooms rooms) {
		ServerLevel level = level(server);
		if (presentSpots == null && level != null && (rules != null || rooms.isCleared(Room.RAILS))
				&& AreaBuild.isLoaded(level, variant.slot())) {
			AreaSnapshot blocks = new AreaSnapshot(level, variant.slot());
			presentSpots = CompletableFuture.supplyAsync(() -> spots(blocks, variant.slot(), variant.markers()),
					Util.backgroundExecutor());
		}
		return Optional.ofNullable(presentSpots).filter(CompletableFuture::isDone).map(CompletableFuture::join);
	}

	private void putChest(ServerLevel level, ReachableSpots spots, Cell at, int rails) {
		BlockPos pos = RoomGround.pos(at);
		Direction facing = Direction.NORTH;
		for (Side side : Side.values()) {
			if (spots.isReachable(at.beside(side, 0)) || spots.isReachable(at.beside(side, 1))) {
				facing = Direction.valueOf(side.name());
			}
		}
		level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), RunJournalData.QUIET);
		chests.add(pos);
		placedChests.add(pos);
		if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
			List<ItemStack> stacks = stacks(rails);
			for (int slot = 0; slot < chest.getContainerSize() && slot < stacks.size(); slot++) {
				chest.setItem(slot, stacks.get(slot));
			}
		}
	}

	private List<ItemStack> stacks(int rails) {
		List<ItemStack> stacks = new ArrayList<>();
		for (int left = rails; left > 0; left -= STACK) {
			stacks.add(rail(Math.min(left, STACK)));
		}
		return stacks;
	}

	/** Rails of this Run: laid on anything (user, 2026-12-11); the pickaxe breaks them again. */
	private ItemStack rail(int count) {
		ItemStack stack = new ItemStack(Items.RAIL, count);
		stack.set(DataComponents.CAN_PLACE_ON, new AdventureModePredicate(List.of(BlockPredicate.Builder.block().build())));
		return RunItems.mark(stack, run.id(), Room.RAILS);
	}

	/** The Run's wooden pickaxe (user, 2026-12-12): it breaks rails and nothing else, and never wears out. */
	private ItemStack pickaxe() {
		ItemStack stack = new ItemStack(Items.WOODEN_PICKAXE);
		stack.set(DataComponents.ITEM_NAME, Look.of(run.dungeonName()).value("Rail Pickaxe"));
		stack.set(DataComponents.CAN_BREAK, new AdventureModePredicate(List.of(
				BlockPredicate.Builder.block().of(BuiltInRegistries.BLOCK, Blocks.RAIL).build())));
		stack.set(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
		return RunItems.markTool(stack, run.id(), Room.RAILS);
	}

	private static List<Cell> stops(VariantMarkers markers) {
		return RailsMarkers.stops(markers).stream().map(b -> new Cell(b.x(), b.y(), b.z())).toList();
	}

	/** The shortest way over the track bed from each stop to each other, {@code -1} where there is none. */
	private static int[][] ways(BlockGetter level, BlockBox box, List<Cell> stops) {
		int[][] ways = new int[stops.size()][stops.size()];
		for (int i = 0; i < stops.size(); i++) {
			java.util.Map<Cell, Integer> found = TrackBed.ways(cell -> canLie(level, box, cell), stops.get(i), stops);
			for (int j = 0; j < stops.size(); j++) {
				ways[i][j] = i == j ? 0 : found.getOrDefault(stops.get(j), -1);
			}
		}
		return ways;
	}

	private static ReachableSpots spots(BlockGetter level, BlockBox box, VariantMarkers markers) {
		Point entrance = RailsMarkers.entrance(markers);
		return ReachableSpots.search(new RoomGround(level, box),
				RoomGround.cell(BlockPos.containing(entrance.x(), entrance.y(), entrance.z())));
	}

	/** Whether a rail lies there or can be laid: nothing in the way (snow is), on anything solid in the area. */
	private static boolean canLie(BlockGetter level, BlockBox box, Cell cell) {
		if (!box.contains(box.dimension(), cell.x(), cell.y(), cell.z())
				|| !box.contains(box.dimension(), cell.x(), cell.y() - 1, cell.z())) {
			return false;
		}
		BlockPos pos = RoomGround.pos(cell);
		BlockState state = level.getBlockState(pos);
		boolean free = state.isAir() || state.getBlock() instanceof BaseRailBlock
				|| state.canBeReplaced() && state.getFluidState().isEmpty();
		return free && Block.canSupportRigidBlock(level, pos.below());
	}

	/** The block a rail lies in where somebody stands, also on something that isn't quite a block high. */
	public static BlockLocation railAt(ServerPlayer player) {
		BlockPos pos = player.blockPosition();
		BlockState feet = player.level().getBlockState(pos);
		BlockPos at = !feet.isAir() && !feet.canBeReplaced() && !(feet.getBlock() instanceof BaseRailBlock) ? pos.above() : pos;
		return new BlockLocation(RunController.dimensionOf(player), at.getX(), at.getY(), at.getZ());
	}

	// ---- rails ----

	private static RailsRun.Track track(ServerLevel level) {
		return cell -> {
			BlockState state = level.getBlockState(RoomGround.pos(cell));
			return state.getBlock() instanceof BaseRailBlock rail
					? Optional.of(RailShape.valueOf(state.getValue(rail.getShapeProperty()).name())) : Optional.empty();
		};
	}

	/**
	 * The Run's pickaxe breaks a rail (left-click): it comes back as a Run rail, never as a drop. The cart's stops and the rail
	 * under the cart stay. Returns whether vanilla may go on breaking it: never.
	 */
	private boolean breakRail(ServerPlayer player, BlockPos pos) {
		ServerLevel level = player.level();
		if (!isIn(level, pos)) {
			return true;
		}
		Cell cell = RoomGround.cell(pos);
		if (level.getBlockState(pos).is(Blocks.RAIL) && isLiving(player) && rules != null && !rules.isOn(cell)
				&& !rules.isStop(cell)) {
			level.destroyBlock(pos, false, player, 0);
			laid.remove(pos);
			RunScores.railMined(run.id(), player.getUUID());
			ItemStack rail = rail(1);
			if (!player.getInventory().add(rail)) {
				level.addFreshEntity(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), rail));
			}
		}
		return false;
	}

	/** Whether this item may be placed there: Run rails only in their own Run's area. Others always. */
	public static boolean mayPlace(BlockPlaceContext context) {
		Optional<RunItems.Mark> mark = RunItems.markOf(context.getItemInHand());
		if (mark.isEmpty() || !(context.getLevel() instanceof ServerLevel level)) {
			return true;
		}
		Rails rails = DungeonsServer.get().rails().get(mark.get().run());
		BlockPos pos = context.getClickedPos();
		boolean allowed = mark.get().room() == Room.RAILS && rails != null && rails.isIn(level, pos)
				&& rails.isIn(level, pos.below()) && context.getPlayer() instanceof ServerPlayer player
				&& rails.isLiving(player);
		if (allowed) {
			rails.laid.add(pos.immutable());
		} else if (context.getPlayer() instanceof ServerPlayer player) {
			player.containerMenu.sendAllDataToRemote(); // the client thinks it placed one
		}
		return allowed;
	}

	/** A rail that comes off by itself (the block below it gone, water, ...) doesn't drop but is at the checkpoint. */
	public static boolean catchDrop(Level level, BlockPos pos, ItemStack stack) {
		if (DungeonsServer.current() == null || !(level instanceof ServerLevel server) || !stack.is(Items.RAIL)) {
			return false;
		}
		Optional<Rails> rails = at(server, pos);
		rails.ifPresent(r -> RunItems.putAtCheckpoint(server.getServer(), r.run, Room.RAILS, r.rail(stack.getCount())));
		return rails.isPresent();
	}

	/** Explosions leave the rails, what the stops lie on and the chests of an active Run alone. */
	public static boolean isProtected(ServerLevel level, BlockPos pos) {
		return DungeonsServer.current() != null && at(level, pos).filter(rails -> rails.chests.contains(pos)
				|| rails.bed.containsKey(pos) || level.getBlockState(pos).getBlock() instanceof BaseRailBlock).isPresent();
	}

	/** The stops' rails look powered (user, 2026-12-11: like powered rails with power on), without any redstone. */
	private void keepPowered(ServerLevel level) {
		for (BlockPos pos : powered) {
			BlockState state = level.isLoaded(pos) ? level.getBlockState(pos) : null;
			if (state != null && state.is(Blocks.POWERED_RAIL) && !state.getValue(PoweredRailBlock.POWERED)) {
				level.setBlock(pos, state.setValue(PoweredRailBlock.POWERED, true), RunJournalData.QUIET);
			}
		}
	}

	/** What the stops lie on stays: no enderman takes any, and no snow settles on it. */
	private void keepBed(ServerLevel level) {
		bed.forEach((pos, state) -> {
			if (!level.isLoaded(pos)) {
				return;
			}
			if (level.getBlockState(pos) != state) {
				level.setBlock(pos, state, RunJournalData.QUIET);
			}
			if (level.getBlockState(pos.above()).is(Blocks.SNOW)) {
				level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), RunJournalData.QUIET);
			}
		});
	}

	// ---- the cart ----

	/**
	 * When the cart has run out of fuel, come off the rails or stands at the end of them away from a station, the party
	 * is offered (in chat) to send it back to the start.
	 */
	private void watchForStuck(MinecraftServer server, boolean returned) {
		RailsRun.State state = rules.state();
		boolean stuck = state == RailsRun.State.EMPTY || state == RailsRun.State.DERAILED
				|| state == RailsRun.State.WAITING && !rules.isAtStation();
		stuckTicks = stuck ? stuckTicks + 1 : 0;
		long now = server.getTickCount();
		if ((returned || stuckTicks == STUCK_TICKS) && now - lastOffer >= OFFER_TICKS) {
			lastOffer = now;
			Look look = Look.of(run.dungeonName());
			Component offer = look.message(returned ? "The cart ran out of fuel and went back to its last station. "
					: "The cart is stuck. ").append(Component.literal("[Send the cart back to the start]")
					.withStyle(style -> style.withColor(ChatFormatting.GOLD).withUnderlined(true)
							.withClickEvent(new ClickEvent.RunCommand("/" + RESET_COMMAND))
							.withHoverEvent(new HoverEvent.ShowText(Component.literal(
									"Back to the cart start with full fuel; the rails stay. Costs "
											+ RunScore.format(RunScore.CART_RESET_POINTS) + " rank points")))));
			Participants.living(server, run).forEach(p -> p.sendSystemMessage(offer));
		}
	}

	/** {@code /dungeoncart reset}: any living Participant of a Run with a cart. Returns 1 if it went back. */
	public static int resetCart(ServerPlayer player) {
		Optional<Rails> found = of(player);
		Look look = Look.of(found.map(r -> r.run.dungeonName()).orElse(""));
		if (found.isEmpty() || found.get().rules == null || !found.get().isLiving(player)) {
			player.sendSystemMessage(look.message("There is no cart of yours to send back"));
			return 0;
		}
		Rails rails = found.get();
		MinecraftServer server = player.level().getServer();
		RunRooms rooms = DungeonsServer.get().runRooms().get(rails.run.id());
		if (rooms == null || rooms.isCleared(Room.RAILS)) {
			player.sendSystemMessage(look.message("The cart has done its job"));
			return 0;
		}
		if (server.getTickCount() - rails.lastReset < RESET_TICKS) {
			return 0; // somebody else just did
		}
		rails.lastReset = server.getTickCount();
		ServerLevel level = rails.level(server);
		if (level == null) {
			return 0;
		}
		rails.puff(level);
		rails.rules.resetToStart(track(level));
		rails.puff(level);
		rails.sound(level, SoundMoment.RAILS_RETURNED);
		RunScores.cartReset(rails.run.id(), player.getUUID());
		Participants.tell(server, rails.run, player.getName().getString() + " sent the cart back to the start (-"
				+ RunScore.format(RunScore.CART_RESET_POINTS) + " rank points)");
		return 1;
	}

	InteractionResult useCart(ServerPlayer player) {
		// Somebody laying rails behind it doesn't want to turn it.
		boolean layingRails = Arrays.stream(InteractionHand.values())
				.anyMatch(hand -> RunItems.markOf(player.getItemInHand(hand)).isPresent());
		if (rules == null || layingRails || !isLiving(player)
				|| !turned.allows(player.getUUID(), player.level().getServer().getTickCount())) {
			return InteractionResult.FAIL;
		}
		rules.turn(track(player.level()));
		sound(player.level(), SoundMoment.RAILS_TURNED);
		return InteractionResult.SUCCESS_SERVER;
	}

	private void showCart(ServerLevel level) {
		if (cart == null || cart.isRemoved()) {
			cart = new RailsCart(level, this);
			name = null;
			placeCart();
			RunEntities.add(level, cart, run.id());
		}
		placeCart();
		Component now = fuelText();
		if (!now.equals(name)) {
			name = now;
			cart.setCustomName(now);
		}
	}

	private void placeCart() {
		Side heading = rules.heading();
		cart.put(rules.x(), rules.y(), rules.z(), (float) Math.toDegrees(Math.atan2(heading.dz(), heading.dx())),
				rules.state() == RailsRun.State.DRIVING);
	}

	private Component fuelText() {
		Look look = Look.of(run.dungeonName());
		String fuel = rules.fuel() + "/" + rules.fullFuel();
		return switch (rules.state()) {
			case DRIVING, ARRIVED -> look.label("Fuel ").append(look.value(fuel));
			case WAITING -> look.label("Fuel ").append(look.value(fuel)).append(look.label(" · right-click to turn around"));
			case EMPTY -> look.value("Out of fuel");
			case DERAILED -> look.value("Off the rails");
		};
	}

	private void blowUpGate(MinecraftServer server, ServerLevel level, RunRooms rooms) {
		puff(level);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, rules.x(), rules.y() + 0.5, rules.z(), 1, 0, 0, 0, 0);
		sound(level, SoundMoment.RAILS_GATE);
		removeCart(level);
		rooms.gate(Room.RAILS).ifPresent(gate -> {
			ServerLevel there = RunController.level(server, gate.dimension());
			if (there != null) {
				blast(there, gate);
			}
		});
		RoomController.clear(server, run, Room.RAILS);
		StoryTeller.santa(server, run, "BOOM! The ice gate is gone - well done! Now on to the castle!");
	}

	/** Only to be seen and heard: nothing is damaged. */
	private void blast(ServerLevel level, BlockBox gate) {
		int most = Math.max(BLAST_STEP, Math.max(gate.size().x(), Math.max(gate.size().y(), gate.size().z())) / 8);
		for (int x = gate.minX(); x <= gate.maxX(); x += most) {
			for (int y = gate.minY(); y <= gate.maxY(); y += most) {
				for (int z = gate.minZ(); z <= gate.maxZ(); z += most) {
					level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, x + 0.5, y + 0.5, z + 0.5, 1, 0, 0, 0, 0);
				}
			}
		}
		Sounds.playAt(level, (gate.minX() + gate.maxX() + 1) / 2.0, (gate.minY() + gate.maxY() + 1) / 2.0,
				(gate.minZ() + gate.maxZ() + 1) / 2.0, run, new SoundCue(SoundMoment.RAILS_GATE, LOWER_AT_GATE));
	}

	private void removeCart(ServerLevel level) {
		if (cart != null) {
			if (!cart.isRemoved()) {
				puff(level);
				cart.discard();
			}
			cart = null;
		}
	}

	private void puff(ServerLevel level) {
		level.sendParticles(ParticleTypes.POOF, rules.x(), rules.y() + 0.5, rules.z(), 15, 0.4, 0.3, 0.4, 0.03);
	}

	private void sound(ServerLevel level, SoundMoment moment) {
		Sounds.playAt(level, rules.x(), rules.y(), rules.z(), run, moment);
	}

	// ---- the end ----

	private void cleanUp(ServerLevel level) {
		if (cart != null) {
			cart.discard();
		}
		emptyContainers(level);
		for (BlockPos pos : placedChests) {
			if (level.getBlockState(pos).is(Blocks.CHEST)) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), RunJournalData.QUIET);
			}
		}
		for (BlockPos pos : laid) {
			if (level.getBlockState(pos).is(Blocks.RAIL) || level.getBlockState(pos).is(Blocks.POWERED_RAIL)) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), RunJournalData.QUIET);
			}
		}
	}

	/** This Run's items go from every chest, barrel and other container in the Slot. */
	private void emptyContainers(ServerLevel level) {
		for (ChunkPos at : AreaBuild.chunksOf(variant.slot())) {
			LevelChunk chunk = level.getChunk(at.x(), at.z());
			for (BlockEntity entity : List.copyOf(chunk.getBlockEntities().values())) {
				if (isIn(level, entity.getBlockPos()) && entity instanceof Container container) {
					RunItems.takeOut(container, run.id(), Room.RAILS);
				}
			}
		}
	}

	private void keepLoaded(ServerLevel level) {
		AreaBuild.chunksOf(variant.slot())
				.forEach(at -> level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, at, 1));
	}

	private ServerLevel level(MinecraftServer server) {
		return RunController.level(server, variant.slot().dimension());
	}

	private boolean isIn(ServerLevel level, BlockPos pos) {
		return variant.slot().contains(RunController.dimensionOf(level), pos.getX(), pos.getY(), pos.getZ());
	}

	private boolean isLiving(ServerPlayer player) {
		return Participants.status(player.level().getServer(), run, player.getUUID()).living();
	}

	private static Optional<Rails> of(ServerPlayer player) {
		DungeonsServer state = DungeonsServer.get();
		return state.runs().runOf(player.getUUID()).map(run -> state.rails().get(run.id()));
	}

	private static Optional<Rails> at(ServerLevel level, BlockPos pos) {
		return DungeonsServer.get().rails().values().stream().filter(rails -> rails.isIn(level, pos)).findFirst();
	}
}
