package se.metacraft.winter_dungeons.core.run;

import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.loot.LootTurns;
import se.metacraft.winter_dungeons.core.util.Clock;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The active Runs, at most one per Dungeon (SPEC.md section 4). A Dungeon with an active Run is locked.
 * Every way a Run ends goes through {@link #tick} (time-out) or {@link #end} (Victory, Defeated,
 * Cancelled), which remove it and report a {@link RunEnd} for the Minecraft layer to apply.
 */
public final class Runs {
	private final Supplier<UUID> runIds;
	/** How long a Boss' death animation may hold its Run open before the Victory counts anyway. */
	static final int BOSS_FALL_LIMIT_TICKS = 200;

	private final Map<String, Run> byDungeon = new TreeMap<>();
	/** Runs whose Boss took its killing blow and is playing its death animation, and when that was. */
	private final Map<UUID, Long> bossFellAt = new HashMap<>();
	/** Won Runs that are held open for the loot ceremony ({@link LootTurns}). */
	private final Set<UUID> looting = new HashSet<>();

	public Runs(Supplier<UUID> runIds) {
		this.runIds = runIds;
	}

	/** Starts a Run with a new Run ID, locking the Dungeon. Time limit: {@link #timeLimitTicks}. */
	public Run start(Dungeon dungeon, Difficulty difficulty, List<UUID> participants, DungeonsConfig config,
			long nowTick, long nowMillis) {
		if (participants.isEmpty()) {
			throw new IllegalArgumentException("A Run needs at least one Participant");
		}
		if (isLocked(dungeon.name())) {
			throw new IllegalStateException(dungeon.name() + " already has an active Run");
		}
		Run run = new Run(runIds.get(), dungeon.name(), difficulty, participants, nowTick, nowMillis,
				timeLimitTicks(dungeon, difficulty, config, participants.size()), dungeon.start(), dungeon.exit());
		byDungeon.put(key(dungeon.name()), run);
		return run;
	}

	/** The share of the base time every party gets, however big; the rest is divided by the party size. */
	private static final double SHARED_TIME = 2.0 / 3;
	/** Bigger parties get the same time as this many players. */
	private static final int MOST_PLAYERS_TIMED = 5;

	/**
	 * The base time is for one player; {@link #SHARED_TIME} of it is fixed and the rest is divided by the party size
	 * (user, 2026-12-26), so with a 60 min base: 40 + 20 / players, i.e. 60:00, 50:00, 46:40, 45:00, and 44:00 from
	 * {@link #MOST_PLAYERS_TIMED} players on.
	 * Then x the difficulty's time multiplier, rounded to whole seconds.
	 *
	 * @param players the party size; below 1 counts as 1
	 */
	public static int timeLimitTicks(Dungeon dungeon, Difficulty difficulty, DungeonsConfig config, int players) {
		double share = SHARED_TIME + (1 - SHARED_TIME) / Math.clamp(players, 1, MOST_PLAYERS_TIMED);
		long seconds = Math.round(dungeon.baseTimeMinutes() * 60 * share * config.difficulty(difficulty).timeLimit());
		return Clock.ticks((int) seconds);
	}

	/** Ends every Run whose timer has reached 0 at {@code nowTick}. */
	public List<RunEnd> tick(long nowTick) {
		List<RunEnd> ended = new ArrayList<>();
		for (Run run : all()) {
			Long fell = bossFellAt.get(run.id());
			if (fell != null) {
				if (isBossGone(run.id(), nowTick)) {
					end(run.id(), EndCause.VICTORY, nowTick).ifPresent(ended::add);
				}
			} else if (run.remainingTicks(nowTick) == 0) {
				end(run.id(), EndCause.TIME_UP, nowTick).ifPresent(ended::add);
			}
		}
		return ended;
	}

	/** Ends the Run with this ID, if it is still active. */
	public Optional<RunEnd> end(UUID runId, EndCause cause, long nowTick) {
		for (Map.Entry<String, Run> entry : byDungeon.entrySet()) {
			Run run = entry.getValue();
			if (run.id().equals(runId)) {
				byDungeon.remove(entry.getKey());
				Long fell = bossFellAt.remove(runId);
				looting.remove(runId);
				long endTick = cause == EndCause.VICTORY && fell != null ? fell : nowTick;
				return Optional.of(new RunEnd(run, cause, run.elapsedTicks(endTick)));
			}
		}
		return Optional.empty();
	}

	/** Admin {@code stop}: ends the Dungeon's active Run as Cancelled. Refused if it has none. */
	public RunEnd stop(String dungeonName, long nowTick) throws DungeonException {
		Run run = active(dungeonName)
				.orElseThrow(() -> new DungeonException(dungeonName + " has no active Run"));
		return end(run.id(), EndCause.CANCELLED, nowTick).orElseThrow();
	}

	/**
	 * Ends the Run as Defeated if it is still active and none of its Participants is living (everyone
	 * fell or is offline).
	 */
	public Optional<RunEnd> defeatIfNoneLiving(UUID runId, Party party, long nowTick) {
		return party.noneLiving() && !bossFellAt.containsKey(runId) ? end(runId, EndCause.DEFEATED, nowTick) : Optional.empty();
	}

	/**
	 * The Run's Boss took its killing blow and is playing its death animation: the Run can't be lost any more,
	 * and its time is the time now. {@link #bossDied} follows when the animation ends.
	 */
	public void bossFalling(UUID runId, long nowTick) {
		if (isActive(runId)) {
			bossFellAt.putIfAbsent(runId, nowTick);
		}
	}

	/**
	 * A Run mob with these entity tags died. If it is the Boss of a still-active Run, that Run ends as a
	 * Victory. Any other mob, or the Boss of an ended Run, changes nothing.
	 */
	public Optional<RunEnd> bossDied(Collection<String> tags, long nowTick) {
		if (!tags.contains(RunMobTag.BOSS)) {
			return Optional.empty();
		}
		return RunMobTag.runOf(tags).flatMap(run -> end(run, EndCause.VICTORY, nowTick));
	}

	/** The active Run whose Boss a mob with these entity tags is. */
	public Optional<Run> runOfBoss(Collection<String> tags) {
		if (!tags.contains(RunMobTag.BOSS)) {
			return Optional.empty();
		}
		return RunMobTag.runOf(tags).flatMap(id -> byDungeon.values().stream().filter(run -> run.id().equals(id)).findFirst());
	}

	/**
	 * The Run's Boss is dead and the loot ceremony begins: the Run is won, its time stands, and it stays active until
	 * it is ended with {@link #end} as a Victory (or stopped).
	 *
	 * @return how long the Run took
	 */
	public long startLooting(Run run, long nowTick) {
		bossFalling(run.id(), nowTick); // keeps the killing blow's time if there was one
		looting.add(run.id());
		return run.elapsedTicks(bossFellAt.getOrDefault(run.id(), nowTick));
	}

	/** Whether the Run's Boss took its killing blow long ago but never finished dying, and nothing has come of it yet. */
	public boolean isBossGone(UUID runId, long nowTick) {
		Long fell = bossFellAt.get(runId);
		return fell != null && !looting.contains(runId) && nowTick - fell > BOSS_FALL_LIMIT_TICKS;
	}

	/** Whether the Run is won and held open for the loot ceremony. */
	public boolean isLooting(UUID runId) {
		return looting.contains(runId);
	}

	public boolean isLocked(String dungeonName) {
		return byDungeon.containsKey(key(dungeonName));
	}

	public Optional<Run> active(String dungeonName) {
		return Optional.ofNullable(byDungeon.get(key(dungeonName)));
	}

	public boolean isActive(UUID runId) {
		return byDungeon.values().stream().anyMatch(run -> run.id().equals(runId));
	}

	/** The active Run this player is a Participant of. */
	public Optional<Run> runOf(UUID player) {
		return byDungeon.values().stream().filter(run -> run.isParticipant(player)).findFirst();
	}

	public List<Run> all() {
		return List.copyOf(byDungeon.values());
	}

	private static String key(String dungeonName) {
		return dungeonName.toLowerCase(Locale.ROOT);
	}
}
