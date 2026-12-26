package se.metacraft.winter_dungeons.core.queue;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EntranceGateTest {
	private static final String DIM = "dungeons:snowy_valley";
	private final EntranceGate gate = new EntranceGate(new BlockBox(DIM, 0, 0, 0, 9, 5, 9),
			new BlockBox(DIM, 0, 0, -50, 9, 5, -1));
	private final UUID sam = UUID.randomUUID();
	private final UUID alex = UUID.randomUUID();

	private static Point at(double z) {
		return new Point(DIM, 5, 1, z, 0f, 0f);
	}

	@Test
	void opensOnceEverybodyIsAtTheEntrance() {
		Map<UUID, Point> living = new LinkedHashMap<>();
		living.put(sam, at(5));
		living.put(alex, at(30));
		EntranceGate.Step waiting = gate.tick(living);
		assertFalse(waiting.open());
		assertEquals(List.of(sam), waiting.atGate());
		assertEquals(1, waiting.gathered());
		assertEquals(2, waiting.party());
		living.put(alex, at(2));
		assertTrue(gate.tick(living).open());
	}

	@Test
	void whoeverGoesBeyondTooEarlyIsSentBack() {
		Map<UUID, Point> living = new LinkedHashMap<>();
		living.put(sam, at(-10));
		living.put(alex, at(30));
		assertEquals(List.of(sam), gate.tick(living).sentBack());
	}

	@Test
	void aSoloPlayerGoesStraightThrough() {
		assertTrue(gate.tick(Map.of(sam, at(5))).open());
	}

	@Test
	void nobodyLivingKeepsItClosed() {
		assertFalse(gate.tick(Map.of()).open());
	}
}
