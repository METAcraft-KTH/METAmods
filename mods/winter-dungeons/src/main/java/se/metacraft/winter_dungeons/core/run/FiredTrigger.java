package se.metacraft.winter_dungeons.core.run;

import se.metacraft.winter_dungeons.core.dungeon.SpawnPoint;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.List;
import java.util.Optional;

/**
 * A Trigger that has just fired during a Run, with the spawn points to spawn and, if the Boss point belongs to
 * it, where the Boss spawns.
 *
 * @param box the Trigger's box, or {@code null} for {@code start}
 */
public record FiredTrigger(String name, List<SpawnPoint> spawnPoints, Optional<Point> boss, BlockBox box) {
	/** How far from its box a Trigger firing is heard, in blocks. */
	public static final double HEARING_RANGE = 32;

	public FiredTrigger {
		spawnPoints = List.copyOf(spawnPoints);
	}

	/**
	 * Whether a Participant here hears this Trigger fire (SPEC.md section 13: "Participants near it"): within
	 * {@link #HEARING_RANGE} blocks of its box. {@code start} has no box, so it is never heard (the Run's teleport
	 * sounds play at that moment instead).
	 */
	public boolean heardAt(Point position) {
		return box != null && box.distanceTo(position.dimension(), position.x(), position.y(), position.z())
				<= HEARING_RANGE;
	}
}
