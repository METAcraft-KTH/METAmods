package se.metacraft.winter_dungeons.core.queue;

import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The way into a new part of the Dungeon the first time (user, 2026-12-12): nobody goes through until every living,
 * online Participant stands at the entrance together. Whoever gets beyond it before that is put back at the entrance.
 * Once the party went in together it stays open for the rest of the Run.
 *
 * @param waiting where the party gathers
 * @param beyond  what lies past the entrance
 */
public record EntranceGate(BlockBox waiting, BlockBox beyond) {

	/**
	 * What happens this tick.
	 *
	 * @param open      the whole party is at the entrance: it is open from now on
	 * @param sentBack  who went beyond too early
	 * @param atGate    who stands at the entrance, waiting
	 * @param gathered  how many of the party are there
	 * @param party     how many living, online Participants there are
	 */
	public record Step(boolean open, List<UUID> sentBack, List<UUID> atGate, int gathered, int party) {
	}

	/** @param living where each living, online Participant is */
	public Step tick(Map<UUID, Point> living) {
		List<UUID> sentBack = new ArrayList<>();
		List<UUID> atGate = new ArrayList<>();
		for (Map.Entry<UUID, Point> player : living.entrySet()) {
			if (waiting.contains(player.getValue())) {
				atGate.add(player.getKey());
			} else if (beyond.contains(player.getValue())) {
				sentBack.add(player.getKey());
			}
		}
		boolean open = !living.isEmpty() && atGate.size() == living.size();
		return new Step(open, open ? List.of() : sentBack, atGate, atGate.size(), living.size());
	}
}
