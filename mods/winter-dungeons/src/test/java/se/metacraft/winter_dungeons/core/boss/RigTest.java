package se.metacraft.winter_dungeons.core.boss;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The shipped rigs and their resource pack models (SPEC.md section 15). */
class RigTest {
	private static final Rig RIG = Rig.load("krampus");

	@Test
	void everyAnimationTheBossPlaysExists() {
		for (String name : List.of("spawn", "idle", "walk", "idle_rage", "walk_rage", "hurt", "charge_loop",
				"charge_stunned", "krampusnacht", "death", "recharge_start", "recharge_loop", "recharge_end",
				"recharge_start_rage", "recharge_loop_rage", "recharge_end_rage")) {
			assertTrue(RIG.lengthTicks(name) > 0);
		}
		for (KrampusAttack attack : KrampusAttack.values()) {
			assertTrue(RIG.lengthTicks(attack.animation(false)) > 0);
			assertTrue(RIG.lengthTicks(attack.animation(true)) > 0);
		}
	}

	@Test
	void everyBoneHasItsModel() {
		for (String bone : RIG.modelBones()) {
			for (String file : List.of("items/krampus/", "models/item/krampus/")) {
				assertNotNull(Rig.class.getResource("/assets/dungeons/" + file + bone + ".json"), file + bone);
			}
		}
		assertNotNull(Rig.class.getResource("/assets/dungeons/textures/item/krampus.png"));
	}

	@Test
	void minionsAndPropsHaveTheirAnimationsAndModels() {
		Map<String, List<String>> used = Map.of(
				"evil_elf", List.of("run", "basic_attack", "dagger_frenzy", "present_bomb", "taunt"),
				"evil_snowman", List.of("run", "basic_attack", "snowball_barrage", "frozen_ground"),
				"toy_soldier", List.of("basic_attack", "bayonet_charge_start", "bayonet_charge_loop", "bayonet_charge_end",
						"defensive_formation_start", "defensive_formation_loop", "defensive_walk", "defensive_block_hit",
						"defensive_formation_end"),
				"cursed_reindeer", List.of("run", "basic_attack", "antler_gore_start", "antler_gore_loop",
						"antler_gore_hit", "stampede"),
				"cursed_caroler", List.of("basic_attack", "cursed_carol_start", "cursed_carol_loop", "cursed_carol_end",
						"screeching_note"),
				"present_bomb", List.of("fly", "fuse", "explode"), "snowball_projectile", List.of("fly", "splat"),
				"ice_patch", List.of("grow", "idle", "melt"), "ghost_reindeer", List.of("spawn", "run", "despawn"));
		used.forEach((name, animations) -> {
			Rig rig = Rig.load(name);
			animations.forEach(a -> assertTrue(rig.lengthTicks(a) > 0));
			for (String bone : rig.modelBones()) {
				assertNotNull(Rig.class.getResource("/assets/dungeons/items/" + name + "/" + bone + ".json"), name + " " + bone);
			}
			assertNotNull(Rig.class.getResource("/assets/dungeons/textures/item/" + name + ".png"), name);
		});
		for (MinionKind kind : MinionKind.values()) {
			for (String always : List.of("spawn", "idle", "walk", "hurt", "death")) {
				assertTrue(Rig.load(kind.rig()).lengthTicks(always) > 0);
			}
		}
	}

	@Test
	void standsOnTheGroundFacingItsYaw() {
		Map<String, Rig.Placement> south = RIG.place(RIG.pose("idle", 0), 0);
		assertTrue(south.get("h_head").pivot().y > 3, "head is up high");
		assertTrue(south.get("foot_r").pivot().y > 0 && south.get("foot_r").pivot().y < 1, "feet are down low");
		assertTrue(south.get("jaw").pivot().z > south.get("hips").pivot().z, "at yaw 0 the face points south (+Z)");
		Map<String, Rig.Placement> west = RIG.place(RIG.pose("idle", 0), 90);
		assertTrue(west.get("jaw").pivot().x < west.get("hips").pivot().x, "at yaw 90 the face points west (-X)");
	}

	@Test
	void fireOnlyShowsWhileBreathing() {
		assertEquals(0, RIG.place(RIG.pose("idle", 1), 0).get("fx_fire1").scale().length(), 1e-3);
		Vector3f breathing = RIG.place(RIG.pose("hellfire_breath", 1.8f), 0).get("fx_fire1").scale();
		assertTrue(breathing.length() > 1);
	}

	@Test
	void hellfireTurnsOnceAroundWithoutSpinningBack() {
		java.util.function.DoubleUnaryOperator yaw = t -> {
			Vector3f to = RIG.place(RIG.pose("hellfire_breath", (float) t), 0).get("fx_fire1").rotation()
					.transform(new Vector3f(0, 0, 1));
			return KrampusShapes.yawTo(to.x, to.z);
		};
		double turned = 0;
		for (double t = 1.2; t < 3.4; t += 0.05) {
			turned += KrampusShapes.turn((float) yaw.applyAsDouble(t), (float) yaw.applyAsDouble(t + 0.05));
		}
		assertEquals(360, Math.abs(turned), 25);
		// The reset from 360 to 0 degrees holds (a step keyframe) instead of whirling back.
		assertEquals(0, KrampusShapes.turn((float) yaw.applyAsDouble(3.72), (float) yaw.applyAsDouble(3.775)), 15);
	}

	@Test
	void stretchingTheChainOnlyMovesTheChain() {
		Rig.Pose pose = RIG.pose("chain_whip", 1);
		Map<String, Rig.Placement> normal = RIG.place(pose, 0);
		Map<String, Rig.Placement> longer = RIG.place(pose, 0, "chain1", 2);
		assertEquals(normal.get("hand_r").pivot(), longer.get("hand_r").pivot());
		float before = normal.get("chain4").pivot().distance(normal.get("chain1").pivot());
		float after = longer.get("chain4").pivot().distance(longer.get("chain1").pivot());
		assertEquals(before * 2, after, 1e-3);
	}

	@Test
	void fasterPlaybackIsShorter() {
		RigAnimator animator = new RigAnimator(RIG, "idle");
		animator.start("chain_whip");
		int played = 0;
		while (!animator.finished()) {
			animator.tick(1.4f);
			played++;
		}
		assertEquals(Math.ceil(46 / 1.4), played, 1);
	}

	@Test
	void loopsWrapAndTheRestHoldTheirEnd() {
		assertEquals(RIG.place(RIG.pose("walk", 0.3f), 0).get("foot_r").pivot(),
				RIG.place(RIG.pose("walk", 0.3f), 0).get("foot_r").pivot());
		assertTrue(RIG.place(RIG.pose("walk", 0.3f), 0).get("foot_r").pivot()
				.equals(RIG.place(RIG.pose("walk", 0.3f + 1.4f), 0).get("foot_r").pivot(), 1e-3f));
		assertTrue(RIG.place(RIG.pose("death", 4), 0).get("chest").pivot()
				.equals(RIG.place(RIG.pose("death", 9), 0).get("chest").pivot(), 1e-5f));
	}

	@Test
	void changingAnimationBlendsInsteadOfJumping() {
		RigAnimator animator = new RigAnimator(RIG, "idle");
		for (int i = 0; i < 10; i++) {
			animator.tick();
		}
		float before = RIG.place(animator.tick(), 0).get("hips").pivot().y;
		animator.start("charge_stunned");
		float first = RIG.place(animator.tick(), 0).get("hips").pivot().y;
		assertTrue(Math.abs(first - before) < 0.15, "hips moved " + (first - before));
		for (int i = 0; i < RIG.lengthTicks("charge_stunned"); i++) {
			animator.tick();
		}
		assertTrue(animator.finished());
	}
}
