import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import de.tomalbrc.bil.core.model.Model;
import de.tomalbrc.bil.core.model.Node;
import de.tomalbrc.bil.core.model.Pose;
import org.joml.Vector3f;
import se.metacraft.winter_dungeons.core.boss.KrampusAttack;
import se.metacraft.winter_dungeons.core.boss.KrampusShapes;
import se.metacraft.winter_dungeons.mc.model.DungeonModels;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The shipped Blockbench models as BIL reads them (SPEC.md section 15). Needs a started game. */
final class ModelTests {
	private static final List<String> EVERY_MOB = List.of("spawn", "idle", "walk", "hurt", "death");
	private static final Map<String, List<String>> PLAYED = Map.ofEntries(
			Map.entry("evil_elf", List.of("run", "basic_attack", "dagger_frenzy", "present_bomb", "taunt")),
			Map.entry("evil_snowman", List.of("run", "basic_attack", "snowball_barrage", "frozen_ground")),
			Map.entry("toy_soldier", List.of("basic_attack", "bayonet_charge_start", "bayonet_charge_loop", "bayonet_charge_end",
					"defensive_formation_start", "defensive_formation_loop", "defensive_walk", "defensive_block_hit",
					"defensive_formation_end")),
			Map.entry("cursed_reindeer", List.of("run", "basic_attack", "antler_gore_start", "antler_gore_loop",
					"antler_gore_hit", "stampede")),
			Map.entry("cursed_caroler", List.of("basic_attack", "cursed_carol_start", "cursed_carol_loop", "cursed_carol_end",
					"screeching_note")),
			Map.entry("frost_golem", List.of("run", "basic_attack", "ground_pound", "snowball_throw")),
			Map.entry("gingerbread_arbalist", List.of("basic_attack", "shoot", "charged_shot")),
			Map.entry("krampus", List.of("idle_rage", "walk_rage", "charge_loop", "charge_stunned", "krampusnacht",
					"recharge_start", "recharge_loop", "recharge_end", "recharge_start_rage", "recharge_loop_rage",
					"recharge_end_rage")));
	private static final Map<String, List<String>> PROPS = Map.of("present_bomb", List.of("fly", "fuse", "explode"),
			"snowball_projectile", List.of("fly", "splat"), "ice_patch", List.of("grow", "idle", "melt"),
			"ghost_reindeer", List.of("spawn", "run", "despawn"), "gingerbread_bolt", List.of("fly"));

	private ModelTests() {
	}

	private static Pose pose(String model, String animation, double seconds, String bone) {
		Model loaded = DungeonModels.get(model);
		Node node = loaded.nodeMap().values().stream().filter(n -> n.name().equals(bone)).findAny().orElseThrow();
		return loaded.animations().get(animation).frames()[(int) Math.round(seconds * 20)].poses().get(node.uuid());
	}

	private static void has(String model, String animation) {
		assertNotNull(DungeonModels.get(model).animations().get(animation), model + " has no " + animation);
	}

	static void everyAnimationPlayedExists() {
		PLAYED.forEach((model, animations) -> {
			EVERY_MOB.forEach(animation -> has(model, animation));
			animations.forEach(animation -> has(model, animation));
		});
		PROPS.forEach((model, animations) -> animations.forEach(animation -> has(model, animation)));
		for (KrampusAttack attack : KrampusAttack.values()) {
			has("krampus", attack.animation(false));
			has("krampus", attack.animation(true));
		}
		assertEquals(DungeonModels.NAMES.size(), PLAYED.size() + PROPS.size());
	}

	static void standsOnTheGroundLookingSouth() {
		assertTrue(pose("krampus", "idle", 0, "h_head").translation().y > 3, "head is up high");
		float foot = pose("krampus", "idle", 0, "foot_r").translation().y;
		assertTrue(foot > 0 && foot < 1, "feet are down low");
		assertTrue(pose("krampus", "idle", 0, "jaw").translation().z > pose("krampus", "idle", 0, "hips").translation().z,
				"the face points south (+Z)");
	}

	static void fireOnlyShowsWhileBreathing() {
		assertEquals(0, pose("krampus", "idle", 1, "fx_fire1").scale().length(), 1e-3);
		assertTrue(pose("krampus", "hellfire_breath", 1.8, "fx_fire1").scale().length() > 1);
	}

	static void hellfireTurnsOnceAroundWithoutSpinningBack() {
		java.util.function.DoubleUnaryOperator yaw = t -> {
			Vector3f to = pose("krampus", "hellfire_breath", t, "fx_fire1").matrix().transformDirection(new Vector3f(0, 0, -1));
			return KrampusShapes.yawTo(to.x, to.z);
		};
		double turned = 0;
		for (double t = 1.2; t < 3.4; t += 0.05) {
			turned += KrampusShapes.turn((float) yaw.applyAsDouble(t), (float) yaw.applyAsDouble(t + 0.05));
		}
		assertEquals(360, Math.abs(turned), 25);
	}

	/** Clients refuse a whole item model if one cube reaches outside -16..32. Returns how many the model has in the pack. */
	static int clientsTakeEveryBone(ZipFile pack, String model) throws IOException {
		int bones = 0;
		for (ZipEntry entry : Collections.list(pack.entries())) {
			if (!entry.getName().startsWith("assets/bil/models/item/" + model + "/") || !entry.getName().endsWith(".json")) {
				continue;
			}
			bones++;
			var json = JsonParser.parseString(new String(pack.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8));
			for (JsonElement cube : json.getAsJsonObject().getAsJsonArray("elements")) {
				for (String corner : List.of("from", "to")) {
					for (JsonElement at : cube.getAsJsonObject().getAsJsonArray(corner)) {
						assertTrue(at.getAsFloat() >= -16 && at.getAsFloat() <= 32, entry.getName() + " reaches " + at);
					}
				}
			}
		}
		return bones;
	}
}
