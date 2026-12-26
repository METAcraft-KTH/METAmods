package se.metacraft.winter_dungeons.core.loot;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** The loot ceremony's turns (SPEC.md section 21). */
class LootTurnsTest {
	private final UUID alex = UUID.randomUUID();
	private final UUID sam = UUID.randomUUID();
	private final Set<UUID> both = Set.of(alex, sam);
	private final LootTurns turns = new LootTurns(List.of(alex, sam), new Random(1));

	/** Ticks until something happens; fails if it isn't that, or not after so many ticks. */
	private void expect(LootTurns.Event event, int after, Set<UUID> online) {
		for (int i = 1; i < after; i++) {
			assertEquals(Optional.empty(), turns.tick(online), "tick " + i + " of " + after);
		}
		assertEquals(Optional.of(event), turns.tick(online));
	}

	@Test
	void oneAfterTheOtherChoosesAChest() {
		expect(LootTurns.Event.TURN_STARTED, LootTurns.INTRO, both);
		assertEquals(Optional.of(alex), turns.chooser());
		assertFalse(turns.choose(sam, 1), "it isn't Sam's turn");
		assertFalse(turns.choose(alex, 5));
		assertTrue(turns.choose(alex, 1));
		assertEquals(LootTurns.Stage.CHOOSING, turns.stage(), "nothing opens before both are chosen");
		assertFalse(turns.choose(alex, 1), "the same one again");
		assertEquals(Optional.empty(), turns.tick(both));
		assertTrue(turns.choose(alex, 4));
		assertFalse(turns.choose(alex, 2), "only two");
		assertEquals(List.of(1, 4), turns.chosen());

		expect(LootTurns.Event.OPENED, LootTurns.BUILD_UP, both);
		expect(LootTurns.Event.OTHERS_OPENED, 40, both); // 2 seconds
		expect(LootTurns.Event.TURN_OVER, LootTurns.LOOK, both);
		assertEquals(Optional.of(alex), turns.chooser(), "Alex stays where they are until Sam's turn");

		expect(LootTurns.Event.TURN_STARTED, LootTurns.GAP, both);
		assertEquals(Optional.of(sam), turns.chooser());
		assertEquals(List.of(), turns.chosen());
		assertTrue(turns.choose(sam, 0));
		assertTrue(turns.choose(sam, 1));
		expect(LootTurns.Event.OPENED, LootTurns.BUILD_UP, both);
		expect(LootTurns.Event.OTHERS_OPENED, LootTurns.OTHERS_AFTER, both);
		expect(LootTurns.Event.TURN_OVER, LootTurns.LOOK, both);
		expect(LootTurns.Event.FINISHED, LootTurns.GAP, both);
		assertEquals(Optional.empty(), turns.tick(both));
	}

	@Test
	void whoTakesTooLongKeepsTheirFirstAndGetsAnyOther() {
		expect(LootTurns.Event.TURN_STARTED, LootTurns.INTRO, both);
		assertEquals(60 * 20, turns.choiceLeft());
		turns.choose(alex, 3);
		expect(LootTurns.Event.TIMED_OUT, LootTurns.CHOICE_LIMIT, both);
		assertEquals(2, Set.copyOf(turns.chosen()).size());
		assertEquals(3, turns.chosen().getFirst());
		assertTrue(turns.chosen().getLast() >= 0 && turns.chosen().getLast() < LootTurns.CHESTS);
		expect(LootTurns.Event.OPENED, LootTurns.BUILD_UP, both);
	}

	@Test
	void whoLeavesBeforeTheirChestIsOpenGetsAnotherTurn() {
		expect(LootTurns.Event.TURN_STARTED, LootTurns.INTRO, both);
		turns.choose(alex, 2);
		turns.choose(alex, 3);
		expect(LootTurns.Event.TURN_OVER, 1, Set.of(sam));
		expect(LootTurns.Event.TURN_STARTED, LootTurns.GAP, Set.of(sam));
		assertEquals(Optional.of(sam), turns.chooser());
		turns.choose(sam, 0);
		turns.choose(sam, 2);
		expect(LootTurns.Event.OPENED, LootTurns.BUILD_UP, both);
		expect(LootTurns.Event.OTHERS_OPENED, LootTurns.OTHERS_AFTER, both);
		expect(LootTurns.Event.TURN_OVER, LootTurns.LOOK, both);
		expect(LootTurns.Event.TURN_STARTED, LootTurns.GAP, both);
		assertEquals(Optional.of(alex), turns.chooser());
	}

	@Test
	void whoLeavesAfterwardsHadTheirTurn() {
		expect(LootTurns.Event.TURN_STARTED, LootTurns.INTRO, Set.of(alex));
		turns.choose(alex, 2);
		turns.choose(alex, 3);
		expect(LootTurns.Event.OPENED, LootTurns.BUILD_UP, Set.of(alex));
		expect(LootTurns.Event.OTHERS_OPENED, LootTurns.OTHERS_AFTER, Set.of());
		expect(LootTurns.Event.TURN_OVER, LootTurns.LOOK, Set.of(alex));
		expect(LootTurns.Event.FINISHED, LootTurns.GAP, Set.of(alex)); // Sam never came back
	}

	@Test
	void nobodyThereIsTheEnd() {
		expect(LootTurns.Event.FINISHED, LootTurns.INTRO, Set.of());
	}

	@Test
	void theLidJumpsFasterAndFaster() {
		List<Integer> at = new ArrayList<>();
		for (int tick = 0; tick <= LootTurns.BUILD_UP; tick++) {
			if (LootTurns.rattles(tick)) {
				at.add(tick);
			}
		}
		for (int i = 2; i < at.size(); i++) {
			assertTrue(at.get(i) - at.get(i - 1) < at.get(i - 1) - at.get(i - 2));
			assertTrue(at.get(i) - at.get(i - 1) > LootTurns.rattleTicks(at.get(i - 1)), "it closes in between");
		}
		int last = at.getLast();
		assertTrue(last + LootTurns.rattleTicks(last) < LootTurns.BUILD_UP);
	}
}
