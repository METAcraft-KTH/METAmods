package se.metacraft.winter_dungeons.core.maze;

import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.Collection;

/** Room 4 in one Run (SPEC.md section 16): ornaments turned in, and when a mob may appear. Not saved. */
public final class MazeRun {
	private final int ornaments;
	private final MazeConfig config;
	private int turnedIn;

	public MazeRun(int ornaments, MazeConfig config) {
		this.ornaments = ornaments;
		this.config = config;
	}

	/** How many there are. */
	public int ornaments() {
		return ornaments;
	}

	public int turnedIn() {
		return turnedIn;
	}

	/** Somebody hangs up the ornaments they carry. Returns whether those were the last ones. */
	public boolean turnIn(int count) {
		boolean before = isDone();
		turnedIn = Math.min(ornaments, turnedIn + count);
		return !before && isDone();
	}

	public boolean isDone() {
		return turnedIn >= ornaments;
	}

	/** {@code Ornaments 3/9}. */
	public String objective() {
		return "Ornaments " + turnedIn + "/" + ornaments;
	}

	/**
	 * Whether somebody is close enough for the mob to appear, and nobody too close. (It must also be out of sight.)
	 *
	 * @param living  where the living Participants are
	 * @param anybody where all players are who could see it
	 */
	public boolean mayAppear(Point place, Collection<Point> living, Collection<Point> anybody) {
		// Asked for every mob still to come, every tick.
		boolean near = false;
		for (Point at : living) {
			near |= distance(at, place) <= config.mobRange();
		}
		if (!near) {
			return false;
		}
		for (Point at : anybody) {
			if (distance(at, place) < config.mobHidden()) {
				return false;
			}
		}
		return true;
	}

	private static double distance(Point a, Point b) {
		if (!a.dimension().equals(b.dimension())) {
			return Double.POSITIVE_INFINITY;
		}
		return Math.sqrt((a.x() - b.x()) * (a.x() - b.x()) + (a.y() - b.y()) * (a.y() - b.y())
				+ (a.z() - b.z()) * (a.z() - b.z()));
	}
}
