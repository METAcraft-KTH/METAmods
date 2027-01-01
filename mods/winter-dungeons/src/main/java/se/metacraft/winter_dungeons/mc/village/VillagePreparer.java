package se.metacraft.winter_dungeons.mc.village;

import com.mojang.datafixers.DataFixer;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.rails.RailsMarkers;
import se.metacraft.winter_dungeons.core.rails.RailsSettings;
import se.metacraft.winter_dungeons.core.rails.TrackBed;
import se.metacraft.winter_dungeons.core.room.PlacedVariant;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.VariantMarkers;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.core.village.VillageDesign;
import se.metacraft.winter_dungeons.core.village.VillagePlan;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.maze.MazePieces;
import se.metacraft.winter_dungeons.mc.room.AreaBuild;
import se.metacraft.winter_dungeons.mc.room.RoomPreparation;
import se.metacraft.winter_dungeons.mc.room.StepTimer;
import se.metacraft.winter_dungeons.mc.room.VariantTemplate;
import se.metacraft.winter_dungeons.mc.room.WorkBudget;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Util;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Builds Room 1's area anew before each Run, with a new village of the user's pieces in it (SPEC.md section 18). The
 * area as it was before any village stood there is taken from the world the first time and kept in the Dungeon's
 * folder; every build starts from it. A village that would leave the cart no way to the gate is planned again.
 */
public final class VillagePreparer implements RoomPreparation.Preparer {
	/** Villages planned before giving up and building none (the area as it is: the cart's way is the admin's). */
	private static final int PLANS = 12;
	private static final int TICKET_TICKS = 20;

	/** What the next Run gets; a different seed or setup builds anew. */
	record Choice(long seed, RailsSettings settings) {
	}

	private final Map<String, Long> seeds = new HashMap<>();
	private final Map<String, VillagePlan.Village> prepared = new HashMap<>();
	/**
	 * Side streets, each with a fuel station at its end (user, 2026-12-11: more fuel stations, in other places); the
	 * village puts {@code VillagePlan.EXTRA_STATIONS} more on its streets, for more ways to choose from.
	 */
	static final int STATIONS = 5;
	/** What the streets are paved with: full blocks, so rails can lie on them. */
	private static final BlockState[] PAVING = {Blocks.COARSE_DIRT.defaultBlockState(), Blocks.COARSE_DIRT.defaultBlockState(),
			Blocks.GRAVEL.defaultBlockState(), Blocks.PACKED_MUD.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(),
			Blocks.COARSE_DIRT.defaultBlockState(), Blocks.GRAVEL.defaultBlockState(), Blocks.SNOW_BLOCK.defaultBlockState()};

	@Override
	public boolean isNeeded(Dungeon dungeon, Room room) {
		return room == Room.RAILS && dungeon.room(room).rails().area() != null;
	}

	@Override
	public Optional<Choice> chosen(MinecraftServer server, Dungeon dungeon, Room room) {
		RailsSettings settings = dungeon.room(Room.RAILS).rails();
		return Optional.ofNullable(seeds.get(key(dungeon))).map(seed -> new Choice(seed, settings));
	}

	@Override
	public void choose(MinecraftServer server, Dungeon dungeon, Room room) {
		seeds.computeIfAbsent(key(dungeon), k -> ThreadLocalRandom.current().nextLong());
	}

	@Override
	public RoomPreparation.Work start(MinecraftServer server, Dungeon dungeon, Room room) {
		Choice choice = chosen(server, dungeon, room).orElseThrow();
		DungeonsMod.LOGGER.info("{}: building the village (seed {})", dungeon.name(), choice.seed());
		return new Build(dungeon.name(), key(dungeon), choice,
				DungeonsServer.get().store().villageGroundFile(dungeon.name(), choice.settings().area()));
	}

	@Override
	public void used(MinecraftServer server, Dungeon dungeon, Room room, RunRooms run) {
		VillagePlan.Village village = Optional.ofNullable(prepared.remove(key(dungeon))).orElse(VillagePlan.Village.NONE);
		dungeon.room(Room.RAILS).rails().placed().ifPresent(placed -> run.setVariant(Room.RAILS, new PlacedVariant(
				placed.name(), placed.slot(), withStations(placed.markers(), village.stations(), placed.slot().dimension()))));
		run.setVillage(village.pieces());
		seeds.remove(key(dungeon));
	}

	/** The village's stations come first after the cart start, then the admin's, then the gate end. */
	static VariantMarkers withStations(VariantMarkers markers, List<Cell> village, String dimension) {
		List<BlockLocation> own = markers.of(RailsMarkers.STATION).stream().map(m -> m.pos1()).toList();
		VariantMarkers changed = markers.without(RailsMarkers.STATION);
		for (Cell station : village) {
			changed = RailsMarkers.addStation(changed, new BlockLocation(dimension, station.x(), station.y(), station.z()));
		}
		for (BlockLocation station : own) {
			changed = RailsMarkers.addStation(changed, station);
		}
		return changed;
	}

	private static String key(Dungeon dungeon) {
		return dungeon.name().toLowerCase(Locale.ROOT);
	}

	/** The village planned on the ground, ready to be built. */
	private record Ready(VillageContent content, VillagePlan.Village plan) {
	}

	private final class Build implements RoomPreparation.Work {
		private final String dungeon;
		private final String key;
		private final Choice choice;
		private final Path groundFile;
		private CompletableFuture<Ready> ready;
		private AreaBuild build;
		/** An old area's ground put back before the new one is taken, so no old village becomes "ground". */
		private AreaBuild restoring;
		private Path restoringFile;
		/** The ground being taken from the world, and then being written to its file. */
		private VariantTemplate.Taking taking;
		private CompletableFuture<Void> writing;
		private int ticks;
		private final StepTimer timer = new StepTimer();

		Build(String dungeon, String key, Choice choice, Path groundFile) {
			this.dungeon = dungeon;
			this.key = key;
			this.choice = choice;
			this.groundFile = groundFile;
		}

		@Override
		public BlockBox area() {
			return choice.settings().area();
		}

		@Override
		public boolean step(MinecraftServer server, ServerLevel level, WorkBudget budget)
				throws RoomPreparation.PreparationException {
			if (ready == null) {
				if (writing != null) {
					if (!writing.isDone()) {
						return false;
					}
					groundWritten();
				} else if (!Files.exists(groundFile)) {
					if (taking == null && restoreOldArea(server, level, budget)) {
						return false;
					}
					if (ticks++ % TICKET_TICKS == 0) {
						AreaBuild.chunksOf(area()).forEach(at ->
								level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, at, 1));
					}
					if (!AreaBuild.isLoaded(level, area())) {
						return false;
					}
					takeGround(level, budget);
					return false;
				}
				DataFixer fixer = server.getFixerUpper();
				ready = CompletableFuture.supplyAsync(() -> plan(fixer), Util.backgroundExecutor());
				return false;
			}
			if (build == null) {
				if (!ready.isDone()) {
					return false;
				}
				build = new AreaBuild(area(), parts().content());
			}
			long start = System.nanoTime();
			boolean done = build.step(level, budget);
			timer.step(start);
			if (done) {
				VillagePlan.Village plan = parts().plan();
				prepared.put(key, plan);
				DungeonsMod.LOGGER.info("{}: village built with {} piece(s), {} street block(s), stations {}: {} block(s)"
						+ " changed in {}", dungeon, plan.pieces().size(), plan.streets().size(), plan.stations(),
						build.changed(), timer.summary());
			}
			return done;
		}

		/**
		 * When the area was moved or resized: the old area's saved ground is put back first, one file at a time, and then
		 * forgotten. Returns whether that is still going on.
		 */
		private boolean restoreOldArea(MinecraftServer server, ServerLevel level, WorkBudget budget)
				throws RoomPreparation.PreparationException {
			if (restoring == null) {
				Optional<Path> old = oldGround();
				if (old.isEmpty()) {
					return false;
				}
				Optional<BlockBox> box = boxOf(old.get());
				try {
					if (box.isPresent()) {
						restoring = new AreaBuild(box.get(), VariantTemplate.load(old.get(), server.getFixerUpper()));
						restoringFile = old.get();
						DungeonsMod.LOGGER.info("{}: putting back the old Rails area {} before taking the new one", dungeon,
								box.get());
					} else {
						Files.delete(old.get());
					}
				} catch (IOException e) {
					throw new RoomPreparation.PreparationException("the old area's ground can't be read: " + e.getMessage());
				}
				return true;
			}
			if (!restoring.step(level, budget)) {
				return true;
			}
			try {
				Files.delete(restoringFile);
			} catch (IOException e) {
				throw new RoomPreparation.PreparationException("the old area's ground can't be deleted: " + e.getMessage());
			}
			restoring = null;
			return true;
		}

		/** Another area's ground of this Dungeon, in this dimension. */
		private Optional<Path> oldGround() {
			Path folder = groundFile.getParent();
			if (!Files.isDirectory(folder)) {
				return Optional.empty();
			}
			String dimension = area().dimension().replaceAll("[^A-Za-z0-9_-]", "_");
			try (var files = Files.list(folder)) {
				return files.filter(f -> !f.equals(groundFile) && f.getFileName().toString().startsWith("ground_" + dimension + "_")
						&& f.getFileName().toString().endsWith(".nbt")).findFirst();
			} catch (IOException e) {
				return Optional.empty();
			}
		}

		/** The box in a ground file's name: its last six numbers. */
		private Optional<BlockBox> boxOf(Path file) {
			String name = file.getFileName().toString();
			java.util.regex.Matcher m = java.util.regex.Pattern
					.compile("_(-?\\d+)_(-?\\d+)_(-?\\d+)_(-?\\d+)_(-?\\d+)_(-?\\d+)\\.nbt$").matcher(name);
			if (!m.find()) {
				return Optional.empty();
			}
			int[] v = new int[6];
			for (int i = 0; i < 6; i++) {
				v[i] = Integer.parseInt(m.group(i + 1));
			}
			return Optional.of(new BlockBox(area().dimension(), v[0], v[1], v[2], v[3], v[4], v[5]));
		}

		/** The area as it is now becomes the ground every village is built on: a little per tick, then written elsewhere. */
		private void takeGround(ServerLevel level, WorkBudget budget) {
			if (taking == null) {
				taking = new VariantTemplate.Taking(area());
			}
			if (taking.step(level, budget)) {
				VariantTemplate.Taking taken = taking;
				writing = CompletableFuture.runAsync(() -> {
					try {
						taken.write(groundFile);
					} catch (IOException e) {
						throw new UncheckedIOException(e);
					}
				}, Util.ioPool());
			}
		}

		private void groundWritten() throws RoomPreparation.PreparationException {
			try {
				writing.join();
				DungeonsMod.LOGGER.info("{}: the Rails area's ground was saved to {}", dungeon, groundFile);
			} catch (CompletionException e) {
				DungeonsMod.LOGGER.error("Can't save the ground of {}'s Rails area", dungeon, e.getCause());
				throw new RoomPreparation.PreparationException("its ground can't be saved (see the log)");
			}
		}

		private Ready plan(DataFixer fixer) {
			VariantTemplate ground;
			try {
				ground = VariantTemplate.load(groundFile, fixer);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			BlockBox area = area();
			if (!ground.size().equals(area.size())) {
				throw new IllegalStateException("the saved ground is " + ground.size() + ", the area " + area.size());
			}
			VillageDesign design = VillageDesign.bundled();
			RailsSettings settings = choice.settings();
			List<Cell> ownStops = RailsMarkers.stops(settings.markers()).stream().map(b -> new Cell(b.x(), b.y(), b.z()))
					.toList();
			List<Cell> stops = new ArrayList<>(ownStops);
			RailsMarkers.entranceIfSet(settings.markers())
					.ifPresent(p -> stops.add(new Cell((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z()))));
			VillagePlan.Area where = new VillagePlan.Area(area.minX(), area.minZ(), area.maxX(), area.maxZ());
			VillagePlan.Terrain terrain = (x, z) -> groundAt(ground, area, x, z);
			Random random = new Random(choice.seed());
			for (int attempt = 0; attempt < PLANS; attempt++) {
				VillagePlan.Village plan = VillagePlan.plan(design, where, terrain, ownStops.getFirst(), ownStops.get(1),
						stops, STATIONS, random);
				VillageContent content = new VillageContent(area, ground, design, plan, terrain, fixer);
				List<Cell> route = new ArrayList<>();
				route.add(ownStops.getFirst());
				route.addAll(plan.stations());
				route.addAll(ownStops.subList(1, ownStops.size()));
				if (cartCanGo(content, area, route)) {
					return new Ready(content, plan);
				}
				DungeonsMod.LOGGER.info("{}: village {} would leave the cart no way to the gate - planning another",
						dungeon, attempt + 1);
			}
			DungeonsMod.LOGGER.warn("{}: no village leaves the cart a way to the gate - building the area without one",
					dungeon);
			return new Ready(new VillageContent(area, ground, design, VillagePlan.Village.NONE, terrain, fixer),
					VillagePlan.Village.NONE);
		}

		private Ready parts() throws RoomPreparation.PreparationException {
			try {
				return ready.join();
			} catch (CompletionException e) {
				DungeonsMod.LOGGER.error("Can't build the village of {}", dungeon, e.getCause());
				throw new RoomPreparation.PreparationException("the village can't be built: " + e.getCause().getMessage());
			}
		}
	}

	/** Where a piece may stand: on open, level ground (snow, earth or stone with nothing on it). */
	private static OptionalInt groundAt(VariantTemplate ground, BlockBox area, int x, int z) {
		int lx = x - area.minX();
		int lz = z - area.minZ();
		if (lx < 0 || lz < 0 || lx >= ground.size().x() || lz >= ground.size().z()) {
			return OptionalInt.empty();
		}
		for (int ly = ground.size().y() - 1; ly >= 0; ly--) {
			BlockState state = ground.state(lx, ly, lz);
			if (state.isAir() || state.is(Blocks.SNOW)) {
				continue;
			}
			boolean open = state.is(Blocks.SNOW_BLOCK) || state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD)
					|| state.is(Blocks.GRAVEL) || state.is(BlockTags.SAND);
			return open && ly < ground.size().y() - 1 ? OptionalInt.of(area.minY() + ly) : OptionalInt.empty();
		}
		return OptionalInt.empty();
	}

	/** Whether rails can still lead from each stop of the cart to the next once the village stands. */
	private static boolean cartCanGo(VillageContent content, BlockBox area, List<Cell> stops) {
		for (int i = 1; i < stops.size(); i++) {
			if (TrackBed.way(cell -> canLie(content, area, cell), stops.get(i - 1), stops.get(i)).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	/** Like {@code Rails.canLie}, on what is about to be built. */
	private static boolean canLie(VillageContent content, BlockBox area, Cell cell) {
		if (!area.contains(area.dimension(), cell.x(), cell.y(), cell.z())
				|| !area.contains(area.dimension(), cell.x(), cell.y() - 1, cell.z())) {
			return false;
		}
		BlockState at = content.state(cell.x() - area.minX(), cell.y() - area.minY(), cell.z() - area.minZ());
		BlockState below = content.state(cell.x() - area.minX(), cell.y() - 1 - area.minY(), cell.z() - area.minZ());
		boolean free = at.getBlock() instanceof BaseRailBlock || at.isAir()
				|| at.canBeReplaced() && at.getFluidState().isEmpty();
		return free && below.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP, SupportType.RIGID);
	}

	/** The ground with the village's pieces on it; positions count from the area's lowest corner. */
	static final class VillageContent implements AreaBuild.Content {
		private final BlockBox area;
		private final VariantTemplate ground;
		private final int groundLayer;
		private final List<VillagePlan.Placed> plan;
		/** The street columns, with the height of their top block. */
		private final Map<VillagePlan.Column, Integer> streets = new HashMap<>();
		private final List<MazePieces.Turned> turned = new ArrayList<>();
		/** Which piece's box each column of the area is in, or -1. */
		private final int[] columns;

		VillageContent(BlockBox area, VariantTemplate ground, VillageDesign design, VillagePlan.Village village,
				VillagePlan.Terrain terrain, DataFixer fixer) {
			this.area = area;
			this.ground = ground;
			this.groundLayer = design.ground();
			List<VillagePlan.Placed> plan = village.pieces();
			this.plan = plan;
			for (VillagePlan.Column column : village.streets()) {
				terrain.ground(column.x(), column.z()).ifPresent(y -> streets.put(column, y));
			}
			int sx = area.size().x();
			int sz = area.size().z();
			this.columns = new int[sx * sz];
			java.util.Arrays.fill(columns, -1);
			for (int i = 0; i < plan.size(); i++) {
				VillagePlan.Placed placed = plan.get(i);
				turned.add(new MazePieces.Turned(MazePieces.template(VillageDesign.FOLDER, placed.piece().id(), fixer),
						placed.turn()));
				for (int x = placed.x(); x <= placed.maxX(); x++) {
					for (int z = placed.z(); z <= placed.maxZ(); z++) {
						int lx = x - area.minX();
						int lz = z - area.minZ();
						if (lx >= 0 && lx < sx && lz >= 0 && lz < sz) {
							columns[lx * sz + lz] = i;
						}
					}
				}
			}
		}

		/** Whether an empty block of a piece has the piece's own blocks both below and above it, like a basement. */
		private boolean isInside(int piece, int lx, int ly, int lz) {
			MazePieces.Turned template = turned.get(piece);
			int height = plan.get(piece).piece().sizeY();
			boolean below = false;
			for (int y = 0; y < ly && !below; y++) {
				below = !template.state(lx, y, lz).isAir();
			}
			if (!below) {
				return false;
			}
			for (int y = ly + 1; y < height; y++) {
				if (!template.state(lx, y, lz).isAir()) {
					return true;
				}
			}
			return false;
		}

		private int pieceAt(int x, int z) {
			return columns[x * area.size().z() + z];
		}

		@Override
		public BlockState state(int x, int y, int z) {
			int i = pieceAt(x, z);
			if (i >= 0) {
				VillagePlan.Placed placed = plan.get(i);
				int wy = area.minY() + y;
				int ly = wy - (placed.groundY() - groundLayer);
				if (ly >= 0 && ly < placed.piece().sizeY()) {
					int lx = area.minX() + x - placed.x();
					int lz = area.minZ() + z - placed.z();
					BlockState state = turned.get(i).state(lx, ly, lz);
					if (!state.isAir()) {
						return state;
					}
					if (isInside(i, lx, ly, lz)) {
						return state; // a basement's room (user, 2026-12-12): no snow of the map in it
					}
				}
				if (wy > placed.groundY()) {
					return Blocks.AIR.defaultBlockState(); // nothing of the open ground (snow) inside a piece
				}
				if (ground.state(x, y, z).isAir() || ground.state(x, y, z).is(Blocks.SNOW)) {
					return Blocks.SNOW_BLOCK.defaultBlockState(); // where the ground is a block lower
				}
			}
			Integer street = streets.get(new VillagePlan.Column(area.minX() + x, area.minZ() + z));
			if (street != null) {
				int wy = area.minY() + y;
				if (wy == street) {
					return PAVING[Math.floorMod((area.minX() + x) * 73_856_093 ^ (area.minZ() + z) * 19_349_663, PAVING.length)];
				}
				if (wy == street + 1 && ground.state(x, y, z).is(Blocks.SNOW)) {
					return Blocks.AIR.defaultBlockState();
				}
			}
			return ground.state(x, y, z);
		}

		@Override
		public Optional<CompoundTag> blockEntity(int x, int y, int z) {
			int i = pieceAt(x, z);
			if (i >= 0) {
				VillagePlan.Placed placed = plan.get(i);
				int ly = area.minY() + y - (placed.groundY() - groundLayer);
				int lx = area.minX() + x - placed.x();
				int lz = area.minZ() + z - placed.z();
				if (ly >= 0 && ly < placed.piece().sizeY() && !turned.get(i).state(lx, ly, lz).isAir()) {
					return turned.get(i).blockEntity(lx, ly, lz);
				}
			}
			return ground.blockEntity(x, y, z);
		}

		@Override
		public void placeEntities(ServerLevel level, BlockPos origin) {
			ground.placeEntities(level, origin);
			for (int i = 0; i < plan.size(); i++) {
				VillagePlan.Placed placed = plan.get(i);
				turned.get(i).placeEntities(level, new BlockPos(placed.x(), placed.groundY() - groundLayer, placed.z()));
			}
		}
	}
}
