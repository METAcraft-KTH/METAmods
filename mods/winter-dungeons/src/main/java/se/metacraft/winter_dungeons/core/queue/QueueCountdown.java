package se.metacraft.winter_dungeons.core.queue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * One Dungeon's Queue Zone countdown (SPEC.md section 2). Never saved: after a restart it starts again.
 * Feed it a {@link QueueSnapshot} every server tick; it remembers who entered first and how far it got.
 */
public final class QueueCountdown {
	private static final int NOT_RUNNING = -1;

	/** Counted-mode players currently in the zone, oldest arrival first. */
	private final Set<UUID> entryOrder = new LinkedHashSet<>();
	private int remainingTicks = NOT_RUNNING;

	public QueueStatus tick(QueueSnapshot snapshot) {
		List<UUID> present = updateEntryOrder(snapshot.inZone());

		if (!snapshot.open() || snapshot.locked()) {
			restart();
			QueueStatus.Phase phase = snapshot.open() ? QueueStatus.Phase.LOCKED : QueueStatus.Phase.CLOSED;
			return new QueueStatus(phase, present, List.of(), 0);
		}
		if (present.isEmpty()) {
			restart();
			return new QueueStatus(QueueStatus.Phase.EMPTY, List.of(), List.of(), 0);
		}

		int max = snapshot.maxPlayers().orElse(Integer.MAX_VALUE);
		List<UUID> counted = present.subList(0, Math.min(max, present.size()));
		List<UUID> full = present.subList(counted.size(), present.size());

		List<UUID> blockers = blockers(counted, snapshot.inZone());
		if (!blockers.isEmpty()) {
			// No countdown while anyone carries restricted items; it starts from full once they're gone.
			restart();
			return new QueueStatus(QueueStatus.Phase.BLOCKED, counted, full, 0, blockers);
		}

		if (remainingTicks == NOT_RUNNING || remainingTicks > snapshot.countdownTicks()) {
			remainingTicks = snapshot.countdownTicks();
		}
		remainingTicks--;
		if (remainingTicks <= 0) {
			if (!snapshot.prepared()) {
				remainingTicks = 1;
				return new QueueStatus(QueueStatus.Phase.PREPARING, counted, full, 0);
			}
			restart();
			return new QueueStatus(QueueStatus.Phase.START, counted, full, 0);
		}
		return new QueueStatus(QueueStatus.Phase.COUNTING, counted, full, remainingTicks);
	}

	/** Back to full on the next tick (e.g. the difficulty was changed). */
	public void restart() {
		remainingTicks = NOT_RUNNING;
	}

	private static List<UUID> blockers(List<UUID> counted, List<QueuePlayer> inZone) {
		Set<UUID> carriers = new HashSet<>();
		for (QueuePlayer player : inZone) {
			if (player.carriesRestrictedItems()) {
				carriers.add(player.id());
			}
		}
		return counted.stream().filter(carriers::contains).toList();
	}

	private List<UUID> updateEntryOrder(List<QueuePlayer> inZone) {
		Set<UUID> now = new LinkedHashSet<>();
		for (QueuePlayer player : inZone) {
			if (player.mode().countsInQueue()) {
				now.add(player.id());
			}
		}
		entryOrder.retainAll(now);
		entryOrder.addAll(now);
		return new ArrayList<>(entryOrder);
	}
}
