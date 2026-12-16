package se.metacraft.endopening;

import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The twelve frame-eyes. During the countdown they drift round under the nebula, each on its own loose orbit, watching
 * whoever is nearest. When it runs out they drift down the shaft, many falling at once, stop over their slots, turn upright
 * and settle into them, in a chase round the frame that quickens until the last few close the ring in a rush.
 */
final class Eyes {

	/** Ticks an eye takes to dive from the nebula to just over its slot, and then to settle into it. */
	private static final int DIVE = 200, SETTLE = 30;
	/** How far an eye sways from side to side on the way down, at most, and how many times. */
	private static final float SWAY = 3, SWAYS = 1.5f;
	private static final int FLIGHT = DIVE + SETTLE;
	/** Ticks after the countdown runs out that the last eye leaves the nebula. */
	private static final int SPREAD = 300;
	/**
	 * When each eye leaves the nebula, in the order they go in, in ticks after the countdown runs out: the gaps shrinking from
	 * one to the next, so the chase quickens, and all far shorter than a flight, so several are on their way down at once.
	 */
	private static final long[] DEPARTURES = departures();
	/** Ticks from the countdown running out to the last eye being in. */
	static final long ALL_IN = SPREAD + FLIGHT;
	/** When the first eye comes out of the middle, the ticks between one and the next, and how long each takes to reach its orbit. */
	private static final int EMERGE_FROM = 60, EMERGE_STAGGER = 12, EMERGE_TICKS = 60;
	private static final float SIZE = 4f;
	/** A real frame-eye's size: 8 pixels across. A diving eye has shrunk to it by this far into the dive. */
	private static final float FRAME_EYE_SIZE = 0.5f, SHRUNK_BY = 0.85f;
	/** How far over its slot an eye stops before settling in. */
	private static final float HOVER_HEIGHT = 2;
	/** How far below the nebula's middle the eyes orbit. */
	private static final float DEPTH = 12;
	private static final double LOOK_RANGE = 250;

	/** How many eyes are in their slots this many ticks after the countdown ran out. */
	static int landed(long elapsed) {
		int landed = 0;
		while (landed < PortalFrame.SLOTS && DEPARTURES[landed] + FLIGHT <= elapsed) landed++;
		return landed;
	}

	private static long[] departures() {
		var gaps = new double[PortalFrame.SLOTS];
		double total = 0;
		for (int i = 1; i < gaps.length; i++) {
			gaps[i] = Math.pow(PortalFrame.SLOTS - i, 1.6) + 2;
			total += gaps[i];
		}
		var departures = new long[PortalFrame.SLOTS];
		double at = 0;
		for (int i = 1; i < gaps.length; i++) {
			at += gaps[i] / total * SPREAD;
			departures[i] = Math.round(at);
		}
		return departures;
	}

	/** Where in the order a slot's eye goes in. */
	private int nthOf(int slot) {
		for (int nth = 0; nth < order.length; nth++) {
			if (order[nth] == slot) return nth;
		}
		throw new IllegalArgumentException("No slot " + slot);
	}

	private static final class Eye {
		final FrameEye body;
		final int slot;
		final Vector3f rest;
		/** How the eye sits once in its slot: turned like the frame block, as the block's model is. */
		final Quaternionf restFacing;
		/** Its own orbit, so they don't move as one: where round it starts, how far out, how high and how fast. */
		final double phase, radius, height, speed;
		/** Where its dive curves through, over the shaft, so each takes its own way down. */
		final Vector3f bend;
		Vector3f position = new Vector3f();
		Quaternionf facing = new Quaternionf();
		@Nullable Vector3f departedFrom;

		Eye(FrameEye body, int slot, Vector3f rest, Direction facing) {
			this.body = body;
			this.slot = slot;
			this.rest = rest;
			// The frame's model is turned clockwise, seen from above, by the facing's angle from south.
			this.restFacing = new Quaternionf().rotateY((float) Math.toRadians(-facing.toYRot()));
			var random = new Random(slot * 7919L + 17);
			phase = random.nextDouble() * Math.PI * 2;
			radius = 24 + random.nextDouble() * 18;
			height = -7 + random.nextDouble() * 10;
			speed = (0.0015 + random.nextDouble() * 0.002) * (random.nextInt(4) == 0 ? -1 : 1);
			bend = new Vector3f((random.nextFloat() - 0.5f) * 10, 12 + random.nextFloat() * 14, (random.nextFloat() - 0.5f) * 10);
		}

		void place(Vector3f at, Quaternionf rotation, float size) {
			position = at;
			facing = rotation;
			body.place(at, rotation, size);
		}
	}

	private final Spectacle sky;
	private final Vector3f frame;
	/** The slots in the order their eyes go in. */
	private final int[] order;
	private final List<Eye> eyes = new ArrayList<>();

	Eyes(Spectacle sky, List<Vector3f> slots, List<Direction> facings, Vector3f frame, int[] order) {
		this.sky = sky;
		this.frame = frame;
		this.order = order;
		for (int i = 0; i < slots.size(); i++) {
			var body = new FrameEye(sky, Spectacle.VIEW_RANGE, Spectacle.STEP);
			// The eye's entity sits at the frame with a box reaching past the nebula, so the game draws it wherever it is.
			body.anchor(frame, 100, (float) Spectacle.NEBULA_HEIGHT - frame.y + 20);
			eyes.add(new Eye(body, i, slots.get(i), facings.get(i)));
		}
	}

	void update() {
		var attachment = sky.getAttachment();
		if (attachment == null) return;
		var origin = attachment.getPos();
		var level = attachment.getWorld();
		for (var eye : eyes) {
			int nth = nthOf(eye.slot);
			long departs = DEPARTURES[nth];
			if (sky.isCollapsing() || sky.animating >= departs + FLIGHT) {
				eye.body.hide();
			} else if (sky.animating >= departs) {
				fly(eye, sky.animating - departs, origin, level);
			} else {
				orbit(eye, origin, level);
			}
		}
	}

	private void orbit(Eye eye, Vec3 origin, ServerLevel level) {
		eye.departedFrom = null;
		// Born from the middle one after another, drifting out to its orbit as it grows.
		float emerge = Easing.smooth((sky.age - EMERGE_FROM - eye.slot * EMERGE_STAGGER) / (float) EMERGE_TICKS);
		if (emerge <= 0.02f) {
			eye.body.hide();
			return;
		}
		int age = sky.age;
		double angle = eye.phase + age * eye.speed * (1 + 0.5 * sky.progress);
		float radius = (float) eye.radius + 4 * (float) Math.sin(eye.phase * 3 + age * 0.011);
		// Below the nebula, so it is in front of them for anyone looking up rather than clouding them over.
		float y = (float) (Spectacle.NEBULA_HEIGHT - DEPTH + eye.height + 2.5 * Math.sin(eye.phase * 2 + age * 0.017));
		var at = new Vector3f(0, (float) Spectacle.NEBULA_HEIGHT - 1, 0)
				.lerp(new Vector3f((float) (Math.cos(angle) * radius), y, (float) (Math.sin(angle) * radius)), emerge);
		var target = nearestPlayer(origin.add(at.x, at.y, at.z), level);
		var look = target == null ? new Vector3f(0, -1, 0) : target.subtract(origin).toVector3f().sub(at);
		eye.place(at, new Quaternionf().rotationTo(new Vector3f(0, 1, 0), look.normalize()), SIZE * emerge);
	}

	/**
	 * Out of the nebula and slowly down the shaft, facing the way it drifts, shrinking to a real eye's size on the way and
	 * coming to a stop just over the slot; then it turns upright and lowers itself in.
	 */
	private void fly(Eye eye, long ticks, Vec3 origin, ServerLevel level) {
		if (eye.departedFrom == null) {
			eye.departedFrom = new Vector3f(eye.position);
			var at = origin.add(eye.position.x, eye.position.y, eye.position.z);
			// Loud enough to carry down to the chamber, low and soft.
			level.playSound(null, at.x, at.y, at.z, SoundEvents.ENDER_EYE_LAUNCH, SoundSource.AMBIENT, 6f, 0.5f + level.getRandom().nextFloat() * 0.2f);
		}
		var hover = new Vector3f(eye.rest).add(0, HOVER_HEIGHT, 0);
		if (ticks < DIVE) {
			float t = ticks / (float) DIVE;
			var over = new Vector3f(frame.x + eye.bend.x, eye.bend.y, frame.z + eye.bend.z);
			var at = fall(eye, over, hover, t);
			var ahead = fall(eye, over, hover, Math.min(1, t + 0.01f)).sub(at);
			var facing = ahead.lengthSquared() > 1e-6 ? new Quaternionf().rotationTo(new Vector3f(0, 1, 0), ahead.normalize()) : eye.facing;
			float size = FRAME_EYE_SIZE + (SIZE - FRAME_EYE_SIZE) * (1 - Easing.smooth(t / SHRUNK_BY));
			eye.place(at, facing, size);
			trail(at, ahead, size, ticks + eye.slot * 7L, origin, level);
			return;
		}
		float s = (ticks - DIVE) / (float) SETTLE;
		var at = new Vector3f(hover).lerp(eye.rest, 1 - (1 - s) * (1 - s));
		// The turn is held from where the dive left it, so the eye rolls over smoothly rather than snapping.
		var facing = new Quaternionf(eye.facing).slerp(eye.restFacing, Easing.smooth(Math.min(1, s * 1.6f)));
		eye.body.place(at, facing, FRAME_EYE_SIZE);
		eye.position = at;
		if (ticks % 6 == 0) {
			level.sendParticles(ParticleTypes.PORTAL, true, false, origin.x + at.x, origin.y + at.y, origin.z + at.z, 3, 0.2, 0.2, 0.2, 0.3);
		}
	}

	/**
	 * Where an eye is {@code t} of the way down: drifting along its curve at a nearly steady pace, easing only a little at
	 * either end, and swaying from side to side most in the middle of the fall, like something light falling.
	 */
	private static Vector3f fall(Eye eye, Vector3f over, Vector3f hover, float t) {
		float u = 0.75f * t + 0.25f * (1 - (float) Math.cos(Math.PI * t)) / 2;
		var at = Easing.bezier(eye.departedFrom, over, hover, u);
		float sway = SWAY * (float) Math.sin(Math.PI * t);
		double angle = Math.PI * 2 * SWAYS * t + eye.phase;
		return at.add(sway * (float) Math.cos(angle), 0, sway * (float) Math.sin(angle));
	}

	/**
	 * Behind a falling eye: two strands of soft light winding round its path, each drifting back the way it came, and now and
	 * then runes like an enchanting table's coming off it. Sent on every update, which is every other tick.
	 */
	private static void trail(Vector3f at, Vector3f heading, float size, long ticks, Vec3 origin, ServerLevel level) {
		var forward = heading.lengthSquared() > 1e-6 ? new Vector3f(heading).normalize() : new Vector3f(0, -1, 0);
		var side = new Vector3f(forward).cross(Math.abs(forward.y) > 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0)).normalize();
		var other = new Vector3f(forward).cross(side).normalize();
		float radius = 0.3f + 0.2f * size;
		for (int strand = 0; strand < 2; strand++) {
			double angle = ticks * 0.45 + Math.PI * strand;
			var point = new Vector3f(side).mul((float) Math.cos(angle) * radius).add(new Vector3f(other).mul((float) Math.sin(angle) * radius)).add(at);
			// With a count of 0 the offset is the particle's motion instead of a spread.
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, true, false, origin.x + point.x, origin.y + point.y, origin.z + point.z, 0, -forward.x, -forward.y, -forward.z, 0.05);
		}
		if (level.getRandom().nextInt(3) == 0) {
			level.sendParticles(ParticleTypes.ENCHANT, true, false, origin.x + at.x, origin.y + at.y, origin.z + at.z, 2, radius, radius, radius, 0.4);
		}
	}

	private static @Nullable Vec3 nearestPlayer(Vec3 from, ServerLevel level) {
		Vec3 best = null;
		double bestDistance = LOOK_RANGE * LOOK_RANGE;
		for (var player : level.players()) {
			if (player.isSpectator()) continue;
			var at = player.getEyePosition();
			double distance = at.distanceToSqr(from);
			if (distance < bestDistance) {
				bestDistance = distance;
				best = at;
			}
		}
		return best;
	}
}
