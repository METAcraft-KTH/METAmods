package se.metacraft.endopening;

import org.joml.Vector3f;

final class Easing {

	private Easing() {
	}

	/** Eases 0 to 1 in and out, clamped. */
	static float smooth(float t) {
		t = Math.clamp(t, 0f, 1f);
		return t * t * (3 - 2 * t);
	}

	static Vector3f bezier(Vector3f a, Vector3f b, Vector3f c, float t) {
		float s = 1 - t;
		return new Vector3f(a).mul(s * s).add(new Vector3f(b).mul(2 * s * t)).add(new Vector3f(c).mul(t * t));
	}
}
