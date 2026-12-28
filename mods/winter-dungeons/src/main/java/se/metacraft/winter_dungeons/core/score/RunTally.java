package se.metacraft.winter_dungeons.core.score;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What one Run counts for its rank while it is played, for the party and for each Participant (user, 2026-12-12;
 * scored by {@link RunScore}). Not saved: Runs are never resumed.
 */
public final class RunTally {
	private int mobsExpected;
	private int mobsKilled;
	private int deaths;
	private int railsMined;
	private int cartResets;
	/** Each Participant's name and counts, in the order they were first named. */
	private final Map<UUID, Counts> players = new LinkedHashMap<>();

	private static final class Counts {
		private String name;
		private int kills;
		private int deaths;
		private int railsMined;
		private int swaps;
		private int presentsFound;
		private int cartResets;

		private Counts(String name) {
			this.name = name;
		}
	}

	/** A Participant, with the name shown in the breakdown (the latest one wins). */
	public void participant(UUID player, String name) {
		players.computeIfAbsent(player, id -> new Counts(name)).name = name;
	}

	/** Mobs that are part of the Run, whether or not they have appeared yet. */
	public void expectMobs(int count) {
		mobsExpected += Math.max(0, count);
	}

	/** Expected mobs that can't appear any more. */
	public void dropMobs(int count) {
		mobsExpected = Math.max(0, mobsExpected - count);
	}

	/** A counted mob died; {@code killer} is the Participant who killed it, or {@code null}. */
	public void mobKilled(UUID killer) {
		mobsKilled++;
		Counts counts = killer == null ? null : players.get(killer);
		if (counts != null) {
			counts.kills++;
		}
	}

	/** A Participant fell. */
	public void fell(UUID player) {
		deaths++;
		Counts counts = players.get(player);
		if (counts != null) {
			counts.deaths++;
		}
	}

	/** A rail was broken with the Run's pickaxe. */
	public void railMined(UUID player) {
		railsMined++;
		Counts counts = players.get(player);
		if (counts != null) {
			counts.railsMined++;
		}
	}

	/** A Participant swapped two jigsaw tiles. */
	public void swapped(UUID player) {
		Counts counts = players.get(player);
		if (counts != null) {
			counts.swaps++;
		}
	}

	/** A Participant picked up a present. */
	public void presentFound(UUID player) {
		Counts counts = players.get(player);
		if (counts != null) {
			counts.presentsFound++;
		}
	}

	/** A Participant sent the cart back to its start. */
	public void cartReset(UUID player) {
		cartResets++;
		Counts counts = players.get(player);
		if (counts != null) {
			counts.cartResets++;
		}
	}

	public int cartResets() {
		return cartResets;
	}

	public int mobsExpected() {
		return mobsExpected;
	}

	/** Never more than were expected. */
	public int mobsKilled() {
		return Math.min(mobsKilled, mobsExpected);
	}

	public int deaths() {
		return deaths;
	}

	public int railsMined() {
		return railsMined;
	}

	/** Each Participant's name, in the order they were named. */
	public Map<UUID, String> names() {
		Map<UUID, String> names = new LinkedHashMap<>();
		players.forEach((id, counts) -> names.put(id, counts.name));
		return names;
	}

	/** What each Participant did, in the order they were named. */
	public List<RunScore.Player> players() {
		List<RunScore.Player> list = new ArrayList<>();
		for (Counts counts : players.values()) {
			list.add(new RunScore.Player(counts.name, counts.kills, counts.deaths, counts.railsMined, counts.swaps,
					counts.presentsFound, counts.cartResets));
		}
		return list;
	}
}
