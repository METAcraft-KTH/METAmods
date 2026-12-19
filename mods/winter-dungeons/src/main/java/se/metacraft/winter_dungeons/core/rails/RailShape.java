package se.metacraft.winter_dungeons.core.rails;

import se.metacraft.winter_dungeons.core.geometry.Side;

import java.util.List;
import java.util.Optional;

/** How a rail lies, named as in vanilla. */
public enum RailShape {
	NORTH_SOUTH(Side.NORTH, Side.SOUTH), EAST_WEST(Side.EAST, Side.WEST),
	/** The first exit of these is one block higher. */
	ASCENDING_EAST(Side.EAST, Side.WEST), ASCENDING_WEST(Side.WEST, Side.EAST),
	ASCENDING_NORTH(Side.NORTH, Side.SOUTH), ASCENDING_SOUTH(Side.SOUTH, Side.NORTH),
	SOUTH_EAST(Side.SOUTH, Side.EAST), SOUTH_WEST(Side.SOUTH, Side.WEST),
	NORTH_WEST(Side.NORTH, Side.WEST), NORTH_EAST(Side.NORTH, Side.EAST);

	private final List<Side> exits;

	RailShape(Side first, Side second) {
		this.exits = List.of(first, second);
	}

	List<Side> exits() {
		return exits;
	}

	/** The exit that isn't this one, if this one is. */
	Optional<Side> other(Side exit) {
		return exits.contains(exit) ? exits.stream().filter(side -> side != exit).findFirst() : Optional.empty();
	}

	boolean climbs() {
		return ordinal() >= ASCENDING_EAST.ordinal() && ordinal() <= ASCENDING_SOUTH.ordinal();
	}

	/** How much higher than the rail's block this exit is. */
	int rise(Side exit) {
		return climbs() && exits.getFirst() == exit ? 1 : 0;
	}

	boolean bends() {
		return exits.getFirst() != exits.getLast().opposite();
	}
}
