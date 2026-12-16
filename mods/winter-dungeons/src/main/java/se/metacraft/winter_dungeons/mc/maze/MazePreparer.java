package se.metacraft.winter_dungeons.mc.maze;

import se.metacraft.winter_dungeons.core.boss.ArenaDesign;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.dungeon.ValleyLayout;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.maze.MazeGeometry;
import se.metacraft.winter_dungeons.core.maze.MazeLayout;
import se.metacraft.winter_dungeons.core.maze.MazePlan;
import se.metacraft.winter_dungeons.core.maze.PreparedMaze;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.room.RoomSettings;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.room.AreaBuild;
import se.metacraft.winter_dungeons.mc.room.RoomPreparation;
import se.metacraft.winter_dungeons.mc.room.StepTimer;
import se.metacraft.winter_dungeons.mc.room.WorkBudget;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.util.Util;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Puts a new maze together from the user's pieces for each Run, and builds the globe with its tree as it was (SPEC.md
 * section 16, Room 4).
 */
public final class MazePreparer implements RoomPreparation.Preparer {
	/** For the next Run, by lower-case Dungeon name; kept until one uses it. */
	private final Map<String, Long> seeds = new HashMap<>();
	private final Map<String, PreparedMaze> prepared = new HashMap<>();
	/** Can't be built as they are. */
	private final Map<MazePlan, String> broken = new HashMap<>();

	@Override
	public boolean isNeeded(Dungeon dungeon, Room room) {
		return room == Room.MAZE;
	}

	@Override
	public Optional<MazePlan> chosen(MinecraftServer server, Dungeon dungeon, Room room) {
		RoomSettings settings = dungeon.room(room);
		// The difficulty chosen on the board: changing it during the countdown builds the maze anew, with its loops.
		DungeonsServer state = DungeonsServer.get();
		double loops = state.config().rooms().maze().difficulty(state.selectedDifficulty(dungeon)).loops();
		return Optional.ofNullable(seeds.get(key(dungeon))).map(seed -> new MazePlan(seed, settings.maze(), settings.gate(),
				loops));
	}

	@Override
	public void choose(MinecraftServer server, Dungeon dungeon, Room room) {
		seeds.computeIfAbsent(key(dungeon), k -> ThreadLocalRandom.current().nextLong());
	}

	@Override
	public RoomPreparation.Work start(MinecraftServer server, Dungeon dungeon, Room room) {
		MazePlan plan = chosen(server, dungeon, room).orElseThrow();
		if (!broken.containsKey(plan)) {
			DungeonsMod.LOGGER.info("{}: putting the maze together (seed {})", dungeon.name(), plan.seed());
		}
		return new Build(server, dungeon, plan);
	}

	@Override
	public void used(MinecraftServer server, Dungeon dungeon, Room room, RunRooms run) {
		Optional.ofNullable(prepared.remove(key(dungeon))).ifPresent(run::setMaze);
		seeds.remove(key(dungeon));
	}

	private static String key(Dungeon dungeon) {
		return dungeon.name().toLowerCase(Locale.ROOT);
	}

	/** Everything that takes a while; {@code arena} is null without one. */
	private record Ready(MazePieces.Grid grid, MazePieces.Globe globe, MazePieces.Turned arena) {
	}

	private final class Build implements RoomPreparation.Work {
		private final String dungeon;
		private final String key;
		private final MazePlan plan;
		private final MazeGeometry.GlobePlace globePlace;
		private final CompletableFuture<Ready> ready;
		private final Optional<MazeGeometry.ArenaPlace> arenaPlace;
		private AreaBuild globe;
		private AreaBuild grid;
		private AreaBuild arena;
		/** Null where there is none, and once it stands. */
		private AreaBuild roof;
		private boolean globeStands;
		private boolean gridStands;
		private final StepTimer timer = new StepTimer();

		Build(MinecraftServer server, Dungeon dungeon, MazePlan plan) {
			this.dungeon = dungeon.name();
			this.key = key(dungeon);
			this.plan = plan;
			this.globePlace = plan.settings().globe().orElseThrow();
			this.arenaPlace = plan.settings().arenaPlace();
			this.ready = broken.containsKey(plan) ? CompletableFuture.failedFuture(new DungeonException(broken.get(plan)))
					: CompletableFuture.supplyAsync(() -> {
						MazeLayout layout;
						try {
							layout = plan.layout();
						} catch (DungeonException e) {
							throw new CompletionException(e); // parts() tells why
						}
						MazePieces.template(globePlace.globe().tree(), server.getFixerUpper()); // so the Run will have it
						MazePieces.Turned arena = arenaPlace.map(place -> new MazePieces.Turned(MazePieces.template(
								ArenaDesign.FOLDER, place.arena().template(), server.getFixerUpper()), place.turn())).orElse(null);
						return new Ready(new MazePieces.Grid(layout, server.getFixerUpper()), new MazePieces.Globe(
								MazePieces.template(globePlace.globe().template(), server.getFixerUpper()), globePlace.turn(),
								globePlace.farDoor()), arena);
					}, Util.backgroundExecutor());
		}

		@Override
		public BlockBox area() {
			if (globe == null || !globeStands) {
				return globe == null ? plan.settings().box() : globePlace.box();
			}
			return gridStands && arenaPlace.isPresent() ? arenaPlace.get().box() : plan.settings().box();
		}

		@Override
		public boolean step(MinecraftServer server, ServerLevel level, WorkBudget budget)
				throws RoomPreparation.PreparationException {
			if (grid == null) {
				if (!ready.isDone()) {
					return false;
				}
				Ready parts = parts();
				globe = new AreaBuild(globePlace.box(), parts.globe());
				grid = new AreaBuild(plan.settings().box(), parts.grid());
				roof = ValleyLayout.mazeRoof(plan.settings().box())
						.map(box -> new AreaBuild(box, (x, y, z) -> Blocks.CONCRETE.black().defaultBlockState())).orElse(null);
				if (parts.arena() != null) {
					arena = new AreaBuild(arenaPlace.orElseThrow().box(), parts.arena());
				}
				return false; // the globe comes first, and only once nobody is there
			}
			long start = System.nanoTime();
			boolean done = false;
			if (!globeStands) {
				globeStands = globe.step(level, budget);
			} else if (!gridStands) {
				if (roof == null) {
					gridStands = grid.step(level, budget);
				} else if (roof.step(level, budget)) {
					roof = null;
				}
				done = gridStands && arena == null;
			} else if (arena.step(level, budget)) {
				done = true;
			}
			timer.step(start);
			if (done) {
				MazeLayout layout = parts().grid().layout();
				prepared.put(key, new PreparedMaze(plan, layout));
				DungeonsMod.LOGGER.info("{}: maze built: {} block(s) changed in {}\n{}", dungeon,
						globe.changed() + grid.changed() + (arena == null ? 0 : arena.changed()), timer.summary(),
						layout.picture());
			}
			return done;
		}

		private Ready parts() throws RoomPreparation.PreparationException {
			try {
				return ready.join();
			} catch (CompletionException e) {
				Throwable cause = e.getCause();
				if (!(cause instanceof DungeonException)) {
					DungeonsMod.LOGGER.error("Can't put the maze of {} together", dungeon, cause);
				}
				broken.put(plan, String.valueOf(cause.getMessage()));
				throw new RoomPreparation.PreparationException(String.valueOf(cause.getMessage()));
			}
		}
	}
}
