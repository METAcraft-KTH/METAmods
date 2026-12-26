package se.metacraft.winter_dungeons.core.item;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.item.SnowballLauncher.Event;

import static org.junit.jupiter.api.Assertions.*;

class CustomToolsTest {
	/** Ticks the launcher from {@code from} up to and including {@code to}; counts its shots. */
	private static int shots;

	private static SnowballLauncher run(SnowballLauncher launcher, long from, long to, boolean held) {
		shots = 0;
		for (long now = from; now <= to; now++) {
			SnowballLauncher.Step step = launcher.tick(now, held);
			launcher = step.launcher();
			if (step.event() == Event.SHOT) {
				shots++;
			}
		}
		return launcher;
	}

	@Test
	void aPowerCoolsDownOnceItHasEnded() {
		ToolAbility.Use use = ToolAbility.PICKAXE.start(100);

		assertTrue(use.isActive(100 + 1199));
		assertFalse(use.isReady(100 + 1199));
		assertFalse(use.isActive(100 + 1200));
		assertTrue(use.isCoolingDown(100 + 1200));
		assertFalse(use.isReady(100 + 1200 + 5999));
		assertTrue(use.isReady(100 + 1200 + 6000));
		assertTrue(ToolAbility.Use.NONE.isReady(0));
	}

	@Test
	void singleShotsWaitForTheAnimation() {
		SnowballLauncher fired = SnowballLauncher.FULL.pull(0).orElseThrow();

		assertEquals(15, fired.ammo());
		assertTrue(fired.pull(11).isEmpty());
		assertEquals(14, fired.pull(12).orElseThrow().ammo());
	}

	@Test
	void aClickJustBeforeItCanFireIsQueued() {
		SnowballLauncher fired = SnowballLauncher.FULL.pull(0).orElseThrow();
		assertTrue(fired.queue(7).isEmpty());

		SnowballLauncher queued = fired.queue(8).orElseThrow();
		assertTrue(queued.queue(9).isEmpty(), "one click, one shot");
		assertEquals(15, run(queued, 9, 11, true).ammo());
		assertEquals(14, run(queued, 9, 30, true).ammo());
		assertEquals(1, shots);
	}

	@Test
	void rapidFireShootsFourInARow() {
		SnowballLauncher rapid = SnowballLauncher.FULL.switchMode(0).orElseThrow();
		assertTrue(rapid.switchMode(4).isEmpty(), "holding the button flips the mode back");

		SnowballLauncher fired = run(rapid.pull(10).orElseThrow(), 11, 40, true);
		assertEquals(3, shots);
		assertEquals(12, fired.ammo());

		run(rapid.pull(10).orElseThrow(), 11, 40, false);
		assertEquals(0, shots, "it fires out of the hand");
	}

	@Test
	void anEmptyLauncherReloadsCompletely() {
		SnowballLauncher launcher = new SnowballLauncher(2, true, 0, false, 0, 1000).pull(0).orElseThrow();
		launcher = run(launcher, 1, 17, true);
		assertEquals(1, shots, "a burst ends with the ammo");
		assertEquals(0, launcher.ammo());
		assertFalse(launcher.reloading());

		launcher = run(launcher, 18, 18 + SnowballLauncher.RELOAD_TICKS - 1, true);
		assertTrue(launcher.reloading());
		assertTrue(launcher.pull(100).isEmpty());

		launcher = run(launcher, 18 + SnowballLauncher.RELOAD_TICKS, 18 + SnowballLauncher.RELOAD_TICKS, false);
		assertEquals(SnowballLauncher.MAX_AMMO, launcher.ammo());
		assertTrue(launcher.pull(1000).isPresent());
	}

	@Test
	void unusedItRefillsOneByOne() {
		SnowballLauncher launcher = new SnowballLauncher(11, false, 0, false, 0, 0).pull(0).orElseThrow();

		assertEquals(10, run(launcher, 1, 59, false).ammo());
		assertEquals(11, run(launcher, 1, 60, false).ammo());
		assertEquals(12, run(launcher, 1, 80, false).ammo());
		assertEquals(16, run(launcher, 1, 1000, false).ammo());
	}
}
