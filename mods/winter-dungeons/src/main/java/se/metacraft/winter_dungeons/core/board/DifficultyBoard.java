package se.metacraft.winter_dungeons.core.board;

import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.queue.QueueCountdown;
import se.metacraft.winter_dungeons.core.util.Clock;

import java.util.Optional;

/**
 * One Dungeon's Difficulty Board (SPEC.md section 3): who may use it, which difficulty the next Run uses and whether
 * others may spectate it. Not saved: Easy (the lowest) and with spectators after a restart.
 */
public final class DifficultyBoard {
	/** How long a change is announced in the zone: 3 s. */
	public static final int ANNOUNCE_TICKS = Clock.ticks(3);

	private Difficulty selected = Difficulty.EASY;
	private boolean spectatorsAllowed = true;
	private DifficultyChange lastChange;
	private long lastChangeTick;

	public Difficulty selected() {
		return selected;
	}

	/** Whether others may spectate the next Run, or the active one: a locked Dungeon's board can't be changed. */
	public boolean spectatorsAllowed() {
		return spectatorsAllowed;
	}

	/** A click on the spectating toggle. The countdown goes on. Returns whether it changed: a refused player can't. */
	public boolean toggleSpectators(Dungeon dungeon, BoardUse use) {
		if (refusal(dungeon, use).isPresent()) {
			return false;
		}
		spectatorsAllowed = !spectatorsAllowed;
		return true;
	}

	/**
	 * A click on a difficulty in the board menu. A real change restarts the Queue Zone countdown and is
	 * returned for broadcasting; re-choosing the current one, or a refused player, changes nothing.
	 */
	public Optional<DifficultyChange> choose(Dungeon dungeon, BoardUse use, Difficulty difficulty,
			QueueCountdown countdown, long nowTick) {
		if (refusal(dungeon, use).isPresent() || difficulty == selected) {
			return Optional.empty();
		}
		selected = difficulty;
		countdown.restart();
		lastChange = new DifficultyChange(use.playerName(), difficulty);
		lastChangeTick = nowTick;
		return Optional.of(lastChange);
	}

	/**
	 * The latest change while it is still being announced in the zone's action bar (instead of the
	 * countdown text, which would otherwise overwrite it within half a second).
	 */
	public Optional<DifficultyChange> announcement(long nowTick) {
		if (lastChange == null || nowTick - lastChangeTick >= ANNOUNCE_TICKS) {
			return Optional.empty();
		}
		return Optional.of(lastChange);
	}

	/** After a Run ends the selection goes back to Easy, with spectators. */
	public void runEnded() {
		spectatorsAllowed = true;
		selected = Difficulty.EASY;
		lastChange = null;
	}

	/** Why this player can't open or use the board right now (shown in their action bar), or empty. */
	public Optional<Refusal> refusal(Dungeon dungeon, BoardUse use) {
		if (!dungeon.letsPlayersIn()) {
			return Optional.of(Refusal.CLOSED);
		}
		if (use.locked()) {
			return Optional.of(Refusal.LOCKED);
		}
		if (!use.inQueueZone()) {
			return Optional.of(Refusal.OUTSIDE_ZONE);
		}
		return Optional.empty();
	}

	/** Why a player can't use the board. Checked in this order. */
	public enum Refusal {
		/** {@code Winter is closed} */
		CLOSED,
		/** {@code Winter in progress – choose difficulty when it ends} */
		LOCKED,
		/** {@code Stand in the Queue Zone to choose a difficulty} */
		OUTSIDE_ZONE;

		public String text(String dungeonName) {
			return switch (this) {
				case CLOSED -> dungeonName + " is closed";
				case LOCKED -> dungeonName + " in progress – choose difficulty when it ends";
				case OUTSIDE_ZONE -> "Stand in the Queue Zone to choose a difficulty";
			};
		}
	}
}
