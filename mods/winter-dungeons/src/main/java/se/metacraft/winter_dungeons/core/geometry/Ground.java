package se.metacraft.winter_dungeons.core.geometry;

/** What somebody walking meets: the blocks of a Room, as far as {@link ReachableSpots} needs to know them. */
public interface Ground {
	enum Kind {
		/** Nothing at all. */
		AIR,
		/** Something one walks through: a torch, a carpet, a door one can open, a rail, ... */
		PASSABLE,
		/** At most half a block high: one stands in it, not on it. */
		LOW,
		/** One can stand on it, but not be in it. */
		SOLID,
		/** Neither: a fence, lava, water, a cactus, or outside the Room. */
		BLOCKED
	}

	Kind at(Cell cell);

	/** Whether this is a block of the track bed. */
	boolean isTrackBed(Cell block);
}
