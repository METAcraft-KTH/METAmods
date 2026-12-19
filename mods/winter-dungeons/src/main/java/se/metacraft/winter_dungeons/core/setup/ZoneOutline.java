package se.metacraft.winter_dungeons.core.setup;

import se.metacraft.winter_dungeons.core.queue.QueueStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The Queue Zone outline shown to the players inside it (SPEC.md section 13): green normally (also while
 * locked or full), red while restricted items block the countdown, none while the Dungeon is closed.
 */
public enum ZoneOutline {
	GREEN(OutlinePart.QUEUE_ZONE.rgb()),
	RED(0xFF5555);

	private final int rgb;

	ZoneOutline(int rgb) {
		this.rgb = rgb;
	}

	/** The particle colour as {@code 0xRRGGBB}. */
	public int rgb() {
		return rgb;
	}

	/** Which outline the zone's players see for this queue tick, if any. */
	public static Optional<ZoneOutline> of(QueueStatus status) {
		return switch (status.phase()) {
			case CLOSED, EMPTY, START -> Optional.empty();
			case BLOCKED -> Optional.of(RED);
			case LOCKED, COUNTING, PREPARING -> Optional.of(GREEN);
		};
	}

	/**
	 * Who sees it: the counted players plus those waiting in a full zone (Survival/Adventure players in the
	 * zone who aren't Participants), and nobody when there is no outline.
	 */
	public static List<UUID> viewers(QueueStatus status) {
		if (of(status).isEmpty()) {
			return List.of();
		}
		List<UUID> viewers = new ArrayList<>(status.counted());
		viewers.addAll(status.full());
		return viewers;
	}
}
