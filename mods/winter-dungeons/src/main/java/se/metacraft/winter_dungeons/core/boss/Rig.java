package se.metacraft.winter_dungeons.core.boss;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The skeleton and animations of one model ({@code rigs/<name>.json}, made from a Blockbench model by
 * {@code tools/krampus/convert.py}). {@link #pose} evaluates a moment of an animation; {@link #place} gives what
 * each bone's item display needs to show it. Model units are 1/16 block; the model looks north (-Z).
 */
public final class Rig {
	private static final float TO_BLOCKS = 1 / 16f;

	/** @param centre middle of the bone's cubes, or {@code null} if it is only a pivot */
	private record Bone(String name, int parent, Vector3f origin, Vector3f rotation, Vector3f centre) {
	}

	/**
	 * Keyframes as {@code [time, x, y, z, hold]} rows per channel (hold 1 = keeps its value until the next one);
	 * {@code null} = the channel isn't animated.
	 */
	private record Track(float[][] rotation, float[][] position, float[][] scale) {
		static final Track NONE = new Track(null, null, null);
	}

	private record Animation(float length, boolean loop, Track[] tracks) {
	}

	/** Every bone's own rotation, position and scale at one moment, before its parents are applied. */
	public static final class Pose {
		private final Quaternionf[] rotation;
		private final Vector3f[] position;
		private final Vector3f[] scale;

		private Pose(int bones) {
			rotation = new Quaternionf[bones];
			position = new Vector3f[bones];
			scale = new Vector3f[bones];
		}

		/** This pose blended towards {@code other}: 0 = this, 1 = other. */
		public Pose blend(Pose other, float amount) {
			Pose out = new Pose(rotation.length);
			for (int i = 0; i < rotation.length; i++) {
				out.rotation[i] = new Quaternionf(rotation[i]).slerp(other.rotation[i], amount);
				out.position[i] = new Vector3f(position[i]).lerp(other.position[i], amount);
				out.scale[i] = new Vector3f(scale[i]).lerp(other.scale[i], amount);
			}
			return out;
		}
	}

	/**
	 * Where a bone is, relative to the mob's feet, in blocks and with his facing applied.
	 *
	 * @param pivot       the bone's pivot
	 * @param translation the middle of the bone's cubes (the item display's translation)
	 * @param rotation    left rotation of the item display
	 * @param scale       scale of the item display
	 */
	public record Placement(Vector3f pivot, Vector3f translation, Quaternionf rotation, Vector3f scale) {
	}

	private final String name;
	private final List<Bone> bones;
	private final Map<String, Animation> animations;

	private Rig(String name, List<Bone> bones, Map<String, Animation> animations) {
		this.name = name;
		this.bones = bones;
		this.animations = animations;
	}

	private static final Map<String, Rig> LOADED = new HashMap<>();

	/** A rig that ships with the mod; read once. */
	public static synchronized Rig load(String name) {
		return LOADED.computeIfAbsent(name, Rig::read);
	}

	private static Rig read(String name) {
		String resource = "/rigs/" + name + ".json";
		try (InputStream in = Rig.class.getResourceAsStream(resource)) {
			if (in == null) {
				throw new IllegalStateException(resource + " is missing from the mod");
			}
			return parse(name, new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static Rig parse(String rigName, JsonObject json) {
		List<Bone> bones = new ArrayList<>();
		Map<String, Integer> index = new HashMap<>();
		for (JsonElement element : json.getAsJsonArray("bones")) {
			JsonObject bone = element.getAsJsonObject();
			String name = bone.get("name").getAsString();
			// Parents come before their children in the file.
			int parent = bone.get("parent").isJsonNull() ? -1 : index.get(bone.get("parent").getAsString());
			index.put(name, bones.size());
			bones.add(new Bone(name, parent, vector(bone.getAsJsonArray("origin")),
					vector(bone.getAsJsonArray("rotation")),
					bone.has("centre") ? vector(bone.getAsJsonArray("centre")) : null));
		}
		Map<String, Animation> animations = new LinkedHashMap<>();
		JsonObject all = json.getAsJsonObject("animations");
		for (String name : all.keySet()) {
			JsonObject animation = all.getAsJsonObject(name);
			Track[] tracks = new Track[bones.size()];
			Arrays.fill(tracks, Track.NONE);
			JsonObject byBone = animation.getAsJsonObject("tracks");
			for (String bone : byBone.keySet()) {
				JsonObject channels = byBone.getAsJsonObject(bone);
				tracks[index.get(bone)] = new Track(keys(channels, "rotation"), keys(channels, "position"),
						keys(channels, "scale"));
			}
			animations.put(name, new Animation(animation.get("length").getAsFloat(),
					"loop".equals(animation.get("loop").getAsString()), tracks));
		}
		return new Rig(rigName, List.copyOf(bones), animations);
	}

	private static Vector3f vector(JsonArray xyz) {
		return new Vector3f(xyz.get(0).getAsFloat(), xyz.get(1).getAsFloat(), xyz.get(2).getAsFloat());
	}

	private static float[][] keys(JsonObject channels, String channel) {
		if (!channels.has(channel)) {
			return null;
		}
		JsonArray rows = channels.getAsJsonArray(channel);
		float[][] keys = new float[rows.size()][5];
		for (int i = 0; i < keys.length; i++) {
			JsonArray row = rows.get(i).getAsJsonArray();
			for (int c = 0; c < row.size(); c++) {
				keys[i][c] = row.get(c).getAsFloat();
			}
		}
		return keys;
	}

	/** Folder of its item models in the resource pack. */
	public String name() {
		return name;
	}

	/** Bones that have a model (and so an item display), in file order. */
	public List<String> modelBones() {
		return bones.stream().filter(b -> b.centre != null).map(Bone::name).toList();
	}

	/** Length of an animation in ticks, rounded up. */
	public int lengthTicks(String animation) {
		return (int) Math.ceil(animation(animation).length * 20 - 1e-3);
	}

	private Animation animation(String name) {
		Animation animation = animations.get(name);
		if (animation == null) {
			throw new IllegalArgumentException(this.name + " has no animation " + name);
		}
		return animation;
	}

	/** The pose at {@code seconds}: looping animations wrap, the others hold their last pose. */
	public Pose pose(String animationName, float seconds) {
		Animation animation = animation(animationName);
		float time = animation.loop ? seconds % animation.length : Math.min(seconds, animation.length);
		float toRadians = (float) (Math.PI / 180);
		Pose pose = new Pose(bones.size());
		for (int i = 0; i < bones.size(); i++) {
			Track track = animation.tracks[i];
			Vector3f degrees = sample(track.rotation, time, 0).add(bones.get(i).rotation);
			pose.rotation[i] = new Quaternionf().rotationZYX(degrees.z * toRadians, degrees.y * toRadians,
					degrees.x * toRadians);
			pose.position[i] = sample(track.position, time, 0);
			pose.scale[i] = sample(track.scale, time, 1);
		}
		return pose;
	}

	private static Vector3f sample(float[][] keys, float time, float missing) {
		if (keys == null || keys.length == 0) {
			return new Vector3f(missing);
		}
		int next = 0;
		while (next < keys.length && keys[next][0] <= time) {
			next++;
		}
		if (next == 0 || next == keys.length) {
			float[] key = keys[next == 0 ? 0 : next - 1];
			return new Vector3f(key[1], key[2], key[3]);
		}
		float[] a = keys[next - 1];
		float[] b = keys[next];
		float t = a[4] != 0 ? 0 : (time - a[0]) / (b[0] - a[0]);
		return new Vector3f(a[1], a[2], a[3]).lerp(new Vector3f(b[1], b[2], b[3]), t);
	}

	/**
	 * Every bone's place in the world for a mob facing {@code yawDegrees} (Minecraft yaw: 0 = south).
	 * An item display turns its model half a turn before applying the left rotation; the result here already
	 * includes the turn back.
	 */
	public Map<String, Placement> place(Pose pose, float yawDegrees) {
		return place(pose, yawDegrees, null, 1);
	}

	/** Like {@link #place(Pose, float)}, with one bone and everything hanging on it enlarged. */
	public Map<String, Placement> place(Pose pose, float yawDegrees, String stretched, float stretch) {
		Quaternionf facing = new Quaternionf().rotationY((float) (Math.PI - Math.toRadians(yawDegrees)));
		Quaternionf halfTurn = new Quaternionf().rotationY((float) Math.PI);
		int count = bones.size();
		Vector3f[] at = new Vector3f[count];
		Quaternionf[] turned = new Quaternionf[count];
		Vector3f[] scaled = new Vector3f[count];
		Map<String, Placement> out = new LinkedHashMap<>();
		for (int i = 0; i < count; i++) {
			Bone bone = bones.get(i);
			at[i] = new Vector3f(bone.origin).add(pose.position[i]);
			turned[i] = new Quaternionf(pose.rotation[i]);
			scaled[i] = new Vector3f(pose.scale[i]);
			if (bone.name.equals(stretched)) {
				scaled[i].mul(stretch);
			}
			if (bone.parent >= 0) {
				int p = bone.parent;
				at[i].sub(bones.get(p).origin).mul(scaled[p]).rotate(turned[p]).add(at[p]);
				turned[i].premul(turned[p]);
				scaled[i].mul(scaled[p]);
			}
			Vector3f middle = new Vector3f(at[i]);
			if (bone.centre != null) {
				middle.add(new Vector3f(bone.centre).sub(bone.origin).mul(scaled[i]).rotate(turned[i]));
			}
			out.put(bone.name, new Placement(
					new Vector3f(at[i]).mul(TO_BLOCKS).rotate(facing),
					middle.mul(TO_BLOCKS).rotate(facing),
					new Quaternionf(facing).mul(turned[i]).mul(halfTurn).normalize(),
					scaled[i]));
		}
		return out;
	}
}
