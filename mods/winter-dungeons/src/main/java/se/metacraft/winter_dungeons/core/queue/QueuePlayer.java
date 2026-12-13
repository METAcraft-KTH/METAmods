package se.metacraft.winter_dungeons.core.queue;

import se.metacraft.winter_dungeons.core.run.PlayerMode;

import java.util.List;
import java.util.UUID;

/**
 * An online player standing inside a Queue Zone this tick.
 *
 * @param restrictedItems the restricted item ids they carry, from {@link AllowedItems#restricted} (SPEC.md section 6)
 */
public record QueuePlayer(UUID id, PlayerMode mode, List<String> restrictedItems) {
	public QueuePlayer {
		restrictedItems = List.copyOf(restrictedItems);
	}

	/** A player carrying only Allowed Items. */
	public QueuePlayer(UUID id, PlayerMode mode) {
		this(id, mode, List.of());
	}

	public boolean carriesRestrictedItems() {
		return !restrictedItems.isEmpty();
	}
}
