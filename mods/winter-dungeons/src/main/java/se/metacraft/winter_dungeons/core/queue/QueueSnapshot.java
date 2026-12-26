package se.metacraft.winter_dungeons.core.queue;

import se.metacraft.winter_dungeons.core.dungeon.Dungeon;

import java.util.List;
import java.util.OptionalInt;

/**
 * What the Minecraft layer sees of one Dungeon's Queue Zone in one tick.
 *
 * @param open           the Dungeon lets players in ({@link Dungeon#letsPlayersIn})
 * @param locked         a Run is active
 * @param inZone         online players inside the box, any game mode, in any order
 * @param maxPlayers     the Dungeon's max party size, if set
 * @param countdownTicks full countdown length (from config)
 * @param prepared       the Dungeon's Rooms are ready for a Run (always, if nothing has to be prepared)
 */
public record QueueSnapshot(boolean open, boolean locked, List<QueuePlayer> inZone, OptionalInt maxPlayers,
		int countdownTicks, boolean prepared) {
	public QueueSnapshot {
		inZone = List.copyOf(inZone);
	}

	/** A Dungeon with nothing to prepare. */
	public QueueSnapshot(boolean open, boolean locked, List<QueuePlayer> inZone, OptionalInt maxPlayers,
			int countdownTicks) {
		this(open, locked, inZone, maxPlayers, countdownTicks, true);
	}
}
