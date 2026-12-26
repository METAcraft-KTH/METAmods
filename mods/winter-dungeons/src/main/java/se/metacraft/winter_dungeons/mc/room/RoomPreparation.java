package se.metacraft.winter_dungeons.mc.room;

import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.core.util.Throttle;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.maze.MazePreparer;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.village.VillagePreparer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Getting a Dungeon's Rooms ready during the Queue Zone countdown (SPEC.md section 16), a little per tick. Never while
 * a Run is active (also of another Dungeon, in the same place), nor while a player is inside the area. What is prepared stays so until a Run uses it or the setup
 * changes. Not saved: after a restart everything is prepared again, so a half-finished or lost one can't be played.
 */
public final class RoomPreparation {
	/** Ops are told again about the same thing after this long. */
	private static final int REMINDER_TICKS = 600;

	/** One kind of thing that Rooms need prepared before each Run; add it to {@link #RoomPreparation}. */
	public interface Preparer {
		boolean isNeeded(Dungeon dungeon, Room room);

		/** What the next Run gets, as a value that changes whenever preparing anew is necessary. Empty before {@link #choose}. */
		Optional<?> chosen(MinecraftServer server, Dungeon dungeon, Room room);

		/** Makes the choice for the next Run, unless it still stands. */
		void choose(MinecraftServer server, Dungeon dungeon, Room room);

		/** Starts preparing what is {@link #chosen}. */
		Work start(MinecraftServer server, Dungeon dungeon, Room room);

		/** A Run starts with what was prepared. */
		void used(MinecraftServer server, Dungeon dungeon, Room room, RunRooms run);
	}

	/** Preparation under way. */
	public interface Work {
		/** Where it changes the world. */
		BlockBox area();

		/** Once per tick while nobody is in the area, until it returns true: finished. */
		boolean step(MinecraftServer server, ServerLevel level, WorkBudget budget) throws PreparationException;
	}

	/** Can't be prepared; ops are told, and it is chosen and tried again. */
	public static final class PreparationException extends Exception {
		public PreparationException(String message) {
			super(message);
		}
	}

	private record Key(String dungeon, Room room, Preparer preparer) {
	}

	private record Job(Object choice, Work work) {
	}

	private final List<Preparer> preparers = List.of(new VariantPreparer(), new VillagePreparer(),
			new MazePreparer());
	private final Map<Key, Object> prepared = new HashMap<>();
	private final Map<Key, Job> jobs = new LinkedHashMap<>();
	/** When ops were last told something. */
	private final Throttle<String> told = new Throttle<>(REMINDER_TICKS);

	/** Whether a Run can start. */
	public boolean isReady(MinecraftServer server, Dungeon dungeon) {
		return needed(dungeon).stream().allMatch(key -> isPrepared(server, dungeon, key));
	}

	private boolean isPrepared(MinecraftServer server, Dungeon dungeon, Key key) {
		Optional<?> chosen = key.preparer().chosen(server, dungeon, key.room());
		return chosen.isPresent() && chosen.get().equals(prepared.get(key));
	}

	/** While a countdown runs: chooses and starts whatever isn't prepared yet. */
	public void begin(MinecraftServer server, Dungeon dungeon) {
		for (Key key : needed(dungeon)) {
			if (isPrepared(server, dungeon, key) || jobs.containsKey(key)) {
				continue;
			}
			key.preparer().choose(server, dungeon, key.room());
			Optional<?> chosen = key.preparer().chosen(server, dungeon, key.room());
			if (chosen.isEmpty()) {
				tellOps(server, dungeon.name() + ": Room " + key.room().displayName()
						+ " can't be prepared: no usable Variant");
			} else if (!isPrepared(server, dungeon, key)) {
				prepared.remove(key);
				jobs.put(key, new Job(chosen.get(), key.preparer().start(server, dungeon, key.room())));
			}
		}
	}

	/** A Run starts: the Rooms as they are now belong to it. */
	void runStarted(MinecraftServer server, Dungeon dungeon, RunRooms run) {
		for (Key key : needed(dungeon)) {
			if (isPrepared(server, dungeon, key)) {
				key.preparer().used(server, dungeon, key.room(), run);
			}
			prepared.remove(key);
		}
	}

	/** Call once per server tick. */
	public void tick(MinecraftServer server) {
		if (jobs.isEmpty()) {
			return;
		}
		WorkBudget budget = new WorkBudget();
		for (Key key : List.copyOf(jobs.keySet())) {
			Job job = jobs.get(key);
			Dungeon dungeon = DungeonsServer.get().dungeons().get(key.dungeon()).orElse(null);
			if (dungeon == null || !needed(dungeon).contains(key)
					|| !key.preparer().chosen(server, dungeon, key.room()).equals(Optional.of(job.choice()))) {
				jobs.remove(key); // the setup changed; the countdown starts it anew
				continue;
			}
			if (DungeonsServer.get().runs().isLocked(dungeon.name())) {
				continue;
			}
			try {
				if (step(server, dungeon, key.room(), job, budget)) {
					jobs.remove(key);
					prepared.put(key, job.choice());
				}
			} catch (PreparationException e) {
				jobs.remove(key);
				tellOps(server, dungeon.name() + ": Room " + key.room().displayName() + " can't be prepared: "
						+ e.getMessage());
			}
		}
	}

	private boolean step(MinecraftServer server, Dungeon dungeon, Room room, Job job, WorkBudget budget)
			throws PreparationException {
		BlockBox area = job.work().area();
		ServerLevel level = RunController.level(server, area.dimension());
		if (level == null) {
			tellOps(server, dungeon.name() + ": Room " + room.displayName() + " can't be prepared: dimension "
					+ area.dimension() + " doesn't exist");
			return false;
		}
		Optional<Run> played = runIn(area);
		if (played.isPresent()) {
			tellOps(server, dungeon.name() + ": Room " + room.displayName() + " can't be prepared: it overlaps a Room of "
					+ played.get().dungeonName() + ", which has an active Run");
			return false;
		}
		List<String> inside = playersIn(level, area);
		if (!inside.isEmpty()) {
			tellOps(server, dungeon.name() + ": Room " + room.displayName() + " can't be prepared while "
					+ String.join(", ", inside) + (inside.size() == 1 ? " is" : " are") + " inside it");
			return false;
		}
		return job.work().step(server, level, budget);
	}

	/** The active Run something in this area was built for: overlaps may have been set up before they were refused. */
	private static Optional<Run> runIn(BlockBox area) {
		DungeonsServer state = DungeonsServer.get();
		return state.runs().all().stream().filter(run -> Optional.ofNullable(state.runRooms().get(run.id()))
				.filter(rooms -> rooms.built().stream().anyMatch(area::intersects)).isPresent()).findFirst();
	}

	private static List<String> playersIn(ServerLevel level, BlockBox box) {
		AABB area = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1);
		return level.players().stream().filter(p -> p.getBoundingBox().intersects(area))
				.map(p -> p.getName().getString()).toList();
	}

	/** Everything the Dungeon's complete Rooms need. */
	private List<Key> needed(Dungeon dungeon) {
		List<Key> needed = new ArrayList<>();
		for (Room room : dungeon.rooms()) {
			if (dungeon.room(room).isComplete(room)) {
				for (Preparer preparer : preparers) {
					if (preparer.isNeeded(dungeon, room)) {
						needed.add(new Key(dungeon.name().toLowerCase(Locale.ROOT), room, preparer));
					}
				}
			}
		}
		return needed;
	}

	private void tellOps(MinecraftServer server, String text) {
		if (told.allows(text, server.getTickCount())) {
			RunController.warnOps(server, text);
		}
	}
}
