package se.metacraft.winter_dungeons.core.loot;

import se.metacraft.winter_dungeons.core.util.Clock;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The turns of the loot ceremony after the Boss (SPEC.md section 21; user, 2026-12-13): one Participant at a time
 * chooses two of five chests. Once both are chosen they build up and open together; {@link #OTHERS_AFTER} later the
 * others open and show what it could have been. Then the next one's turn begins, with closed chests.
 *
 * <p>Somebody who leaves before their chests are open loses nothing: their turn comes again if they are back before the
 * others are through. Who takes too long gets the missing chests at random, so nobody can hold up the party.
 */
public final class LootTurns {
	public static final int CHESTS = 5;
	/** How many of them everybody gets. */
	public static final int CHOICES = 2;
	/** From the Boss' death to the first turn: the Victory title and the party's rank are shown meanwhile. */
	public static final int INTRO = Clock.ticks(6);
	/** How long somebody may take to choose. */
	public static final int CHOICE_LIMIT = Clock.ticks(60);
	/** From the last click to the open lids. */
	public static final int BUILD_UP = 60;
	/** From the open lids to the others. */
	public static final int OTHERS_AFTER = Clock.ticks(2);
	/** How long all of them are looked at. */
	public static final int LOOK = Clock.ticks(4);
	/** The lids close before the next turn. */
	public static final int GAP = 15;
	/** While building up the lids jump open for a moment at these ticks: ever faster. */
	private static final Set<Integer> RATTLES = Set.of(2, 16, 28, 37, 44, 49, 53);

	public enum Stage {
		INTRO, CHOOSING, BUILDING_UP, OPEN, ALL_OPEN, GAP, FINISHED
	}

	/** What just happened. */
	public enum Event {
		/** {@link #chooser} may choose now. */
		TURN_STARTED,
		/** {@link #chosen} was filled up at random because the time was up; clicks go through {@link #choose}. */
		TIMED_OUT,
		/** {@link #chosen} open: the items are {@link #chooser}'s. */
		OPENED,
		OTHERS_OPENED,
		/** The chests close: the turn is over, or its chooser left before getting anything. */
		TURN_OVER,
		FINISHED
	}

	/** Who still has to choose, in order. */
	private final List<UUID> waiting;
	private final Random random;
	private Stage stage = Stage.INTRO;
	private int ticks;
	private UUID chooser;
	private final List<Integer> chosen = new ArrayList<>();

	public LootTurns(List<UUID> order, Random random) {
		this.waiting = new ArrayList<>(order);
		this.random = random;
	}

	/** Call once per tick with the Participants who are online. */
	public Optional<Event> tick(Set<UUID> online) {
		ticks++;
		if ((stage == Stage.CHOOSING || stage == Stage.BUILDING_UP) && !online.contains(chooser)) {
			waiting.add(chooser);
			return enter(Stage.GAP, Event.TURN_OVER);
		}
		return switch (stage) {
			case INTRO -> ticks >= INTRO ? next(online) : Optional.empty();
			case GAP -> ticks >= GAP ? next(online) : Optional.empty();
			case CHOOSING -> {
				if (ticks < CHOICE_LIMIT) {
					yield Optional.empty();
				}
				while (chosen.size() < CHOICES) {
					int chest = random.nextInt(CHESTS);
					if (!chosen.contains(chest)) {
						chosen.add(chest);
					}
				}
				yield enter(Stage.BUILDING_UP, Event.TIMED_OUT);
			}
			case BUILDING_UP -> ticks >= BUILD_UP ? enter(Stage.OPEN, Event.OPENED) : Optional.empty();
			case OPEN -> ticks >= OTHERS_AFTER ? enter(Stage.ALL_OPEN, Event.OTHERS_OPENED) : Optional.empty();
			case ALL_OPEN -> ticks >= LOOK ? enter(Stage.GAP, Event.TURN_OVER) : Optional.empty();
			case FINISHED -> Optional.empty();
		};
	}

	private Optional<Event> next(Set<UUID> online) {
		Optional<UUID> next = waiting.stream().filter(online::contains).findFirst();
		if (next.isEmpty()) {
			return enter(Stage.FINISHED, Event.FINISHED);
		}
		chooser = next.get();
		waiting.remove(chooser);
		chosen.clear();
		return enter(Stage.CHOOSING, Event.TURN_STARTED);
	}

	private Optional<Event> enter(Stage next, Event event) {
		stage = next;
		ticks = 0;
		return Optional.of(event);
	}

	/** Somebody clicked a chest. Returns whether it is now one of their choices; with the last one they start to build up. */
	public boolean choose(UUID player, int chest) {
		if (stage != Stage.CHOOSING || !player.equals(chooser) || chest < 0 || chest >= CHESTS
				|| chosen.contains(chest)) {
			return false;
		}
		chosen.add(chest);
		if (chosen.size() == CHOICES) {
			stage = Stage.BUILDING_UP;
			ticks = 0;
		}
		return true;
	}

	public Stage stage() {
		return stage;
	}

	/** Ticks since the stage began. */
	public int ticks() {
		return ticks;
	}

	/** Whose turn it is, or was until the next one's starts. Empty before the first. */
	public Optional<UUID> chooser() {
		return Optional.ofNullable(chooser);
	}

	/** The chests chosen so far, in that order; 0 is the leftmost. */
	public List<Integer> chosen() {
		return List.copyOf(chosen);
	}

	/** Ticks left to choose. */
	public int choiceLeft() {
		return stage == Stage.CHOOSING ? CHOICE_LIMIT - ticks : 0;
	}

	/** Whether the chosen chests' lids jump at this tick of the build-up. */
	public static boolean rattles(int tick) {
		return RATTLES.contains(tick);
	}

	/** How long the lids stay up then: wider jumps towards the end. */
	public static int rattleTicks(int tick) {
		return tick < BUILD_UP / 2 ? 1 : 2;
	}
}
