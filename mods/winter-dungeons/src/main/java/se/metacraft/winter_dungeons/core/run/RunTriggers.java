package se.metacraft.winter_dungeons.core.run;

import se.metacraft.winter_dungeons.core.dungeon.BossPoint;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.dungeon.MobMarkers;
import se.metacraft.winter_dungeons.core.dungeon.SpawnPoint;
import se.metacraft.winter_dungeons.core.dungeon.Trigger;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.room.VariantMarkers;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Which Triggers of one Run have fired (SPEC.md section 7). Copies the Dungeon's Triggers and spawn points
 * at Run start, so setup changes take effect from the next Run, and takes over those of the Run's Variants. Each
 * Trigger fires once per Run. Not saved: Runs are never resumed.
 */
public final class RunTriggers {
	private final List<SpawnPoint> startPoints = new ArrayList<>();
	private final Optional<Point> startBoss;
	/** Those that haven't fired: the Dungeon's, sorted by name ignoring case, then the Variants'. */
	private final List<FiredTrigger> boxes = new ArrayList<>();
	private boolean started;

	private RunTriggers(Dungeon dungeon, Collection<VariantMarkers> variants) {
		startPoints.addAll(dungeon.spawnPointsOf(Trigger.START));
		startBoss = bossOf(dungeon, Trigger.START);
		for (Trigger trigger : dungeon.triggers()) {
			add(trigger, dungeon.spawnPointsOf(trigger.name()), bossOf(dungeon, trigger.name()));
		}
		for (VariantMarkers markers : variants) {
			List<SpawnPoint> points = MobMarkers.spawnPoints(markers);
			points.stream().filter(p -> Trigger.isStart(p.trigger())).forEach(startPoints::add);
			for (Trigger trigger : MobMarkers.triggers(markers)) {
				add(trigger, points.stream().filter(p -> p.trigger().equals(trigger.name())).toList(), Optional.empty());
			}
		}
	}

	private void add(Trigger trigger, List<SpawnPoint> points, Optional<Point> boss) {
		if (trigger.box() != null) {
			boxes.add(new FiredTrigger(trigger.name(), points, boss, trigger.box()));
		}
	}

	/** Of a Run without Variants. */
	public static RunTriggers of(Dungeon dungeon) {
		return of(dungeon, List.of());
	}

	/** @param variants the markers of the Run's Variants, where they are in the world */
	public static RunTriggers of(Dungeon dungeon, Collection<VariantMarkers> variants) {
		return new RunTriggers(dungeon, variants);
	}

	/** Fires the {@code start} Trigger (once). */
	public List<FiredTrigger> start() {
		if (started) {
			return List.of();
		}
		started = true;
		return List.of(new FiredTrigger(Trigger.START, startPoints, startBoss, null));
	}

	/**
	 * Fires every unfired box Trigger that contains one of these positions.
	 *
	 * @param livingParticipants feet positions of the Run's living, online Participants
	 */
	public List<FiredTrigger> enter(List<Point> livingParticipants) {
		return enter(livingParticipants, false);
	}

	/** @param holdBoss the Trigger with the Boss point doesn't fire now, even if entered */
	public List<FiredTrigger> enter(List<Point> livingParticipants, boolean holdBoss) {
		List<FiredTrigger> fired = boxes.stream()
				.filter(trigger -> !holdBoss || trigger.boss().isEmpty())
				.filter(trigger -> livingParticipants.stream().anyMatch(trigger.box()::contains)).toList();
		boxes.removeAll(fired);
		return fired;
	}

	/** The Boss point's position if it belongs to this Trigger. */
	private static Optional<Point> bossOf(Dungeon dungeon, String trigger) {
		return Optional.ofNullable(dungeon.bossPoint()).filter(boss -> boss.trigger().equalsIgnoreCase(trigger))
				.map(BossPoint::position);
	}
}
