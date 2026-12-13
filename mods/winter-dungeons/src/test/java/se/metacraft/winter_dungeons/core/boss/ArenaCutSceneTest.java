package se.metacraft.winter_dungeons.core.boss;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.dungeon.ValleyLayout;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.geometry.Side;
import se.metacraft.winter_dungeons.core.maze.MazeGeometry;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The cut scene at the Boss arena (SPEC.md section 18). */
class ArenaCutSceneTest {
	private static final String VALLEY = ValleyLayout.DIMENSION;
	private final ArenaCutScene scene = new ArenaCutScene(10.5, 90, 20.5, Side.SOUTH);

	@Test
	void itBeginsAboveThePorchAndAlwaysLooksAtTheMiddle() {
		ArenaCutScene.Pose start = scene.at(0);
		assertTrue(start.z() > 40, "on the porch's side: " + start);
		assertTrue(start.y() > 100);

		for (int tick = 0; tick <= ArenaCutScene.TICKS; tick += 10) {
			ArenaCutScene.Pose pose = scene.at(tick);
			double yaw = Math.toRadians(pose.yaw());
			// Looking along -sin(yaw), cos(yaw) points at the middle.
			double dx = 10.5 - pose.x();
			double dz = 20.5 - pose.z();
			double along = (-Math.sin(yaw) * dx + Math.cos(yaw) * dz) / Math.hypot(dx, dz);
			assertTrue(along > 0.99, "tick " + tick + ": " + pose);
			assertTrue(pose.pitch() > 0, "looks down at tick " + tick);
		}
	}

	@Test
	void itEndsCloseToTheBoss() {
		ArenaCutScene.Pose end = scene.at(ArenaCutScene.TICKS);
		assertTrue(Math.hypot(end.x() - 10.5, end.z() - 20.5) < 10);
		assertTrue(ArenaCutScene.BOSS_AT < ArenaCutScene.TITLE_AT && ArenaCutScene.TITLE_AT < ArenaCutScene.TICKS);
	}

	@Test
	void itWaitsForTheWholeParty() {
		BlockBox porch = new BlockBox(VALLEY, 0, 90, 0, 4, 96, 10);
		Point in = new Point(VALLEY, 2, 91, 5, 0f, 0f);
		Point out = new Point(VALLEY, 2, 91, 30, 0f, 0f);

		assertTrue(ArenaCutScene.allGathered(List.of(in, in), porch));
		assertFalse(ArenaCutScene.allGathered(List.of(in, out), porch));
		assertFalse(ArenaCutScene.allGathered(List.of(), porch));
	}

	@Test
	void theArenaKnowsWhereThePartyWaitsAndLands() {
		ValleyLayout layout = ValleyLayout.bundled();
		MazeGeometry.ArenaPlace arena = layout.maze().arena(layout.exit(), ArenaDesign.bundled());

		BlockLocation porch = arena.porch();
		assertTrue(arena.waiting().contains(VALLEY, porch.x(), porch.y(), porch.z()));
		Point landing = arena.landing();
		assertFalse(arena.waiting().contains(landing));
		assertTrue(arena.box().contains(landing));
		assertEquals(Side.SOUTH, arena.porchSide());
		assertEquals(Side.NORTH.yaw(), landing.yaw(), "looks at the Boss");
	}
}
