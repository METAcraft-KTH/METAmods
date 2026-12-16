package se.metacraft.winter_dungeons.mc.model;

import de.tomalbrc.bil.core.model.Pose;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Where a bone is in its model, in blocks, for a model looking south: BIL's {@link Pose}, but blendable. Never changed
 * after it is made.
 */
record BoneShape(Vector3f translation, Quaternionf left, Vector3f scale, Quaternionf right) {
	static BoneShape of(Pose pose) {
		return new BoneShape(pose.translation(), pose.leftRotation(), pose.scale(), pose.rightRotation());
	}

	/** Blended towards {@code other}: 0 = this, 1 = other. */
	BoneShape towards(BoneShape other, float amount) {
		return new BoneShape(translation.lerp(other.translation, amount, new Vector3f()),
				left.slerp(other.left, amount, new Quaternionf()), scale.lerp(other.scale, amount, new Vector3f()),
				right.slerp(other.right, amount, new Quaternionf()));
	}

	/** Enlarged around {@code pivot}. */
	BoneShape stretched(Vector3f pivot, float factor) {
		return new BoneShape(translation.sub(pivot, new Vector3f()).mul(factor).add(pivot), left,
				scale.mul(factor, new Vector3f()), right);
	}

	/** Whether it is shrunk to nothing, which leaves no rotation to read from BIL's pose. */
	boolean isGone() {
		return scale.lengthSquared() < 1e-6f;
	}

	Quaternionf rotation() {
		return left.mul(right, new Quaternionf());
	}
}
