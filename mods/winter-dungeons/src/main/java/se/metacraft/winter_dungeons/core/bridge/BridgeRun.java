package se.metacraft.winter_dungeons.core.bridge;

import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Walk;
import se.metacraft.winter_dungeons.core.room.Room;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Room 2 in one Run (SPEC.md section 16): who falls off the bridge, when the Evil Snowmen appear, can be shot and are
 * dead (which starts phase 2), and how everybody walks. Not saved: Runs are never resumed.
 */
public final class BridgeRun {
	/** Nobody moves this far sideways in a tick without being teleported. */
	private static final double TELEPORT_DISTANCE = 8;
	/** A move this big is no walking. */
	private static final double MOST_STEP = 2;
	/** Walking is averaged over this many ticks, as moves arrive irregularly. */
	private static final int WALK_TICKS = 6;
	/** Blocks per tick: a little more than sprinting. */
	private static final double FASTEST_WALK = 0.3;

	/** Where a living Participant is. */
	public record Standing(Point at, boolean onGround) {
	}

	/**
	 * What to do after one tick.
	 *
	 * @param sentBack      who fell off the bridge
	 * @param spawnSnowmen  somebody came near them for the first time
	 * @param phaseTwo      all snowmen are dead: phase 2 starts (once)
	 * @param removeSnowmen an admin cleared the Room with snowmen left
	 */
	public record Step(List<UUID> sentBack, boolean spawnSnowmen, boolean phaseTwo, boolean removeSnowmen) {
	}

	private final List<Point> snowmen;
	private final BlockBox far;
	private final BlockBox bounds;
	private final double wakeDistance;

	/** Who was on (or above) the bridge and hasn't stood elsewhere since. */
	private final Set<UUID> onBridge = new HashSet<>();
	private final Map<UUID, Deque<Point>> trails = new HashMap<>();
	private boolean farReached;
	private boolean spawned;
	private int snowmenLeft;
	private boolean phaseTwo;
	private boolean over;

	/** @param settings complete */
	public BridgeRun(BridgeSettings settings, BridgeConfig config) {
		this.wakeDistance = config.wakeDistance();
		this.snowmen = settings.snowmenInOrder();
		this.far = settings.far();
		this.bounds = settings.bounds();
	}

	/**
	 * Call every tick.
	 *
	 * @param living  where the living Participants are
	 * @param cleared whether the Room is cleared
	 */
	public Step tick(Map<UUID, Standing> living, boolean cleared) {
		List<UUID> sentBack = new ArrayList<>();
		boolean spawn = false;
		trails.keySet().retainAll(living.keySet());
		onBridge.retainAll(living.keySet());
		for (Map.Entry<UUID, Standing> entry : living.entrySet()) {
			UUID player = entry.getKey();
			Point at = entry.getValue().at();
			if (isFallingOff(player, at)) {
				sentBack.add(player);
				onBridge.remove(player);
				trails.remove(player);
				continue;
			}
			if (bounds.contains(at)) {
				onBridge.add(player);
			} else if (entry.getValue().onGround() || isTeleport(player, at)) {
				onBridge.remove(player);
			}
			follow(player, at);
			farReached |= far.contains(at);
			if (!spawned && !cleared && snowmen.stream().anyMatch(s -> distance(s, at) <= wakeDistance)) {
				spawned = true;
				spawn = true;
				snowmenLeft = snowmen.size();
			}
		}
		boolean remove = cleared && !over && spawned && !phaseTwo;
		over |= cleared;
		boolean starts = spawned && !spawn && !over && !phaseTwo && snowmenLeft == 0;
		phaseTwo |= starts;
		return new Step(sentBack, spawn, starts, remove);
	}

	/** Whether a Participant who is here has fallen off the bridge and is about to be sent back. */
	public boolean isFallingOff(UUID player, Point at) {
		return onBridge.contains(player) && at.dimension().equals(bounds.dimension()) && at.y() < bounds.minY()
				&& !isTeleport(player, at);
	}

	private boolean isTeleport(UUID player, Point at) {
		Deque<Point> trail = trails.get(player);
		if (trail == null) {
			return false;
		}
		Point last = trail.getLast();
		return !last.dimension().equals(at.dimension())
				|| Math.hypot(at.x() - last.x(), at.z() - last.z()) > TELEPORT_DISTANCE;
	}

	private void follow(UUID player, Point at) {
		Deque<Point> trail = trails.computeIfAbsent(player, p -> new ArrayDeque<>());
		if (!trail.isEmpty() && distance(trail.getLast(), at) > MOST_STEP) {
			trail.clear();
		}
		trail.addLast(at);
		if (trail.size() > WALK_TICKS + 1) {
			trail.removeFirst();
		}
	}

	/** How a Participant has been walking lately. */
	public Walk walk(UUID player) {
		Deque<Point> trail = trails.get(player);
		if (trail == null || trail.size() < 2) {
			return Walk.STANDING;
		}
		int ticks = trail.size() - 1;
		return new Walk((trail.getLast().x() - trail.getFirst().x()) / ticks,
				(trail.getLast().z() - trail.getFirst().z()) / ticks).atMost(FASTEST_WALK);
	}

	/** Until somebody has been on the far side, arrows and the like don't hurt the snowmen. */
	public boolean projectilesHurt() {
		return farReached;
	}

	public void setSnowmenLeft(int left) {
		snowmenLeft = left;
	}

	public boolean isPhaseTwo() {
		return phaseTwo;
	}

	/** For the action bar. */
	public String objective() {
		if (phaseTwo) {
			return "Solve the jigsaws";
		}
		return Room.BRIDGE.objective() + (spawned ? " (" + snowmenLeft + " left)" : "");
	}

	private static double distance(Point a, Point b) {
		return a.dimension().equals(b.dimension())
				? Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.y() - b.y(), 2) + Math.pow(a.z() - b.z(), 2))
				: Double.POSITIVE_INFINITY;
	}
}
