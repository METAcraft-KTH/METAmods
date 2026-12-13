package se.metacraft.winter_dungeons.core.room;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class VariantPicksTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private static final BlockBox SLOT = new BlockBox(OVERWORLD, 0, 0, 0, 9, 9, 9);
	private static final BlockBox ELSEWHERE = new BlockBox(OVERWORLD, 10, 0, 0, 19, 9, 9);

	private final Random random = new Random(19);
	private final VariantPicks picks = new VariantPicks();

	private String pick(String... usable) {
		return picks.pick("Winter", Room.RAILS, List.of(usable), random).orElseThrow();
	}

	@Test
	void everyVariantGetsPicked() {
		Set<String> picked = new HashSet<>();
		for (int i = 0; i < 100; i++) {
			picked.add(pick("a", "b", "c"));
			picks.used("Winter", Room.RAILS);
		}
		assertEquals(Set.of("a", "b", "c"), picked);
	}

	@Test
	void neverTheOneThePreviousRunHad() {
		String previous = "";
		for (int i = 0; i < 100; i++) {
			String next = pick("a", "b", "c");
			assertNotEquals(previous, next);
			picks.used("Winter", Room.RAILS);
			previous = next;
		}
	}

	@Test
	void theOnlyVariantIsPickedAgain() {
		pick("a");
		picks.used("Winter", Room.RAILS);

		assertEquals("a", pick("a"));
	}

	@Test
	void aPickIsKeptUntilARunUsesIt() {
		String first = pick("a", "b", "c", "d", "e");
		for (int i = 0; i < 50; i++) {
			assertEquals(first, pick("a", "b", "c", "d", "e"));
		}
		assertEquals(Optional.of(first), picks.picked("winter", Room.RAILS));

		picks.used("Winter", Room.RAILS);
		assertEquals(Optional.empty(), picks.picked("Winter", Room.RAILS));
	}

	@Test
	void aPickThatCantBeUsedAnyMoreIsReplaced() {
		pick("a");

		assertEquals("b", pick("b"));
		assertEquals(Optional.empty(), picks.pick("Winter", Room.RAILS, List.of(), random));
		assertEquals(Optional.empty(), picks.picked("Winter", Room.RAILS));
	}

	@Test
	void roomsAndDungeonsPickOnTheirOwn() {
		pick("a");

		assertEquals(Optional.empty(), picks.picked("Winter", Room.BRIDGE));
		assertEquals(Optional.empty(), picks.picked("Summer", Room.RAILS));
		picks.used("Winter", Room.BRIDGE);
		assertEquals(Optional.of("a"), picks.picked("Winter", Room.RAILS));
	}

	@Test
	void savedPicksContinue() {
		pick("a");
		picks.used("Winter", Room.RAILS);
		pick("a", "b");

		VariantPicks back = new VariantPicks(picks.entries());

		assertEquals(Optional.of("b"), back.picked("Winter", Room.RAILS));
		back.used("Winter", Room.RAILS);
		assertEquals(Optional.of("a"), back.pick("Winter", Room.RAILS, List.of("a", "b"), random));
	}

	@Test
	void aBuildInASlotCantBeSavedOnceTheSlotHoldsSomethingElse() throws DungeonException {
		picks.checkNotPastedOver("Winter", Room.RAILS, "a", SLOT);

		picks.pasting("Winter", Room.RAILS, "a", SLOT);
		assertEquals("The Rails Slot holds a half-pasted Variant - build this Variant elsewhere",
				assertThrows(DungeonException.class,
						() -> picks.checkNotPastedOver("Winter", Room.RAILS, "a", SLOT)).getMessage());

		picks.pasted("Winter", Room.RAILS);
		picks.checkNotPastedOver("Winter", Room.RAILS, "A", SLOT);
		assertEquals("The Rails Slot holds Variant a - build this Variant elsewhere",
				assertThrows(DungeonException.class,
						() -> picks.checkNotPastedOver("Winter", Room.RAILS, "b", SLOT)).getMessage());
		assertThrows(DungeonException.class, () -> picks.checkNotPastedOver("Winter", Room.BRIDGE, "a", SLOT));
		picks.checkNotPastedOver("Winter", Room.RAILS, "b", ELSEWHERE);
	}

	@Test
	void aRemovedRoomOrDungeonIsForgotten() throws DungeonException {
		pick("a");
		picks.pasting("Winter", Room.RAILS, "a", SLOT);
		picks.pick("Winter", Room.BRIDGE, List.of("p"), random);

		picks.forget("winter", Room.RAILS);
		assertEquals(Optional.empty(), picks.picked("Winter", Room.RAILS));
		picks.checkNotPastedOver("Winter", Room.RAILS, "b", SLOT);

		picks.forget("Winter");
		assertEquals(List.of(), picks.entries());
	}
}
