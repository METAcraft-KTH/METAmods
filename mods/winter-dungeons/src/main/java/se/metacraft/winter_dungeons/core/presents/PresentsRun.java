package se.metacraft.winter_dungeons.core.presents;

import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.room.Room;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The presents of one Run (SPEC.md section 16): where they lie, and the party's shared count of those carried and
 * turned in. They aren't items, so nothing happens to them when somebody falls or leaves.
 */
public final class PresentsRun {
	/** Half a player and half a present, and a little more. */
	private static final double REACH = 0.8;
	private static final double PLAYER_HEIGHT = 1.8;
	private static final double PRESENT_HEIGHT = 0.6;

	/** A present nobody has collected; {@code at} is the middle of its bottom. */
	public record Present(int id, Point at) {
	}

	public record Collected(UUID player, Present present) {
	}

	private final Map<Room, Integer> counts = new EnumMap<>(Room.class);
	private final Set<Room> waiting = EnumSet.noneOf(Room.class);
	private final List<Present> lying = new ArrayList<>();
	private int placed;
	private int carried;
	private int turnedIn;

	/** @param rooms the Rooms that will get {@code perRoom} presents each */
	public PresentsRun(int perRoom, Collection<Room> rooms) {
		this(rooms.stream().collect(java.util.stream.Collectors.toMap(room -> room, room -> perRoom)));
	}

	/** @param counts how many presents each Room gets (user, 2026-12-12: 10 in all, over village, bridge and maze) */
	public PresentsRun(Map<Room, Integer> counts) {
		counts.forEach((room, count) -> {
			if (count > 0) {
				this.counts.put(room, count);
				this.waiting.add(room);
			}
		});
	}

	/** How many presents the Room gets. */
	public int count(Room room) {
		return counts.getOrDefault(room, 0);
	}

	/** The Rooms whose presents haven't been placed yet. */
	public Set<Room> waiting() {
		return Set.copyOf(waiting);
	}

	/** Puts a Room's presents where they can be collected. */
	public void place(Room room, List<Point> places) {
		if (!waiting.remove(room)) {
			throw new IllegalStateException(room + " already has its presents");
		}
		places.forEach(at -> lying.add(new Present(placed++, at)));
	}

	/** Those nobody has collected yet. */
	public List<Present> lying() {
		return List.copyOf(lying);
	}

	/**
	 * Call every tick. Whoever touches a present collects it for the party.
	 *
	 * @param living where the living Participants are
	 */
	public List<Collected> tick(Map<UUID, Point> living) {
		List<Collected> collected = new ArrayList<>();
		for (Present present : lying()) {
			living.entrySet().stream().filter(player -> touches(player.getValue(), present.at())).findFirst()
					.ifPresent(player -> {
						lying.remove(present);
						carried++;
						collected.add(new Collected(player.getKey(), present));
					});
		}
		return collected;
	}

	private static boolean touches(Point player, Point present) {
		double up = present.y() - player.y();
		return player.dimension().equals(present.dimension()) && Math.abs(player.x() - present.x()) <= REACH
				&& Math.abs(player.z() - present.z()) <= REACH && up >= -PRESENT_HEIGHT && up <= PLAYER_HEIGHT;
	}

	/** Somebody uses the tree. Returns how many were carried. */
	public int turnIn() {
		int count = carried;
		turnedIn += count;
		carried = 0;
		return count;
	}

	public int carried() {
		return carried;
	}

	public int turnedIn() {
		return turnedIn;
	}

	/** How many there are in this Run, collected or not. */
	public int offered() {
		return placed + waiting.stream().mapToInt(this::count).sum();
	}

	/** For the action bar: {@code Presents 5/16 (3 carried)}; the 5 include those turned in. */
	public String counter() {
		return "Presents " + (carried + turnedIn); // only how many (user, 2026-12-11), not how many there are
	}

	/** {@code count} of the spots an admin marked, or all if there are fewer. */
	public static List<Point> choose(List<Point> marked, int count, Random random) {
		List<Point> order = new ArrayList<>(marked);
		Collections.shuffle(order, random);
		return List.copyOf(order.subList(0, Math.min(count, order.size())));
	}
}
