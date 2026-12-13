package se.metacraft.winter_dungeons.core.boss;

/** Plays a rig's animations one tick at a time, blending out of the old pose when the animation changes. */
public final class RigAnimator {
	private static final int BLEND_TICKS = 4;

	private final Rig rig;
	private String current;
	private float ticks;
	private Rig.Pose from;
	private Rig.Pose pose;

	public RigAnimator(Rig rig, String first) {
		this.rig = rig;
		this.current = first;
		this.pose = rig.pose(first, 0);
	}

	public String current() {
		return current;
	}

	/** Keeps playing {@code animation} if it already is; otherwise starts it. */
	public void keep(String animation) {
		if (!current.equals(animation)) {
			start(animation);
		}
	}

	/** Starts {@code animation} from its beginning. */
	public void start(String animation) {
		rig.lengthTicks(animation); // refuses an unknown name
		from = pose;
		current = animation;
		ticks = 0;
	}

	/** Moves one tick on at normal speed and returns the pose to show. */
	public Rig.Pose tick() {
		return tick(1);
	}

	/** Moves {@code speed} animation ticks on and returns the pose to show. */
	public Rig.Pose tick(float speed) {
		ticks += speed;
		pose = rig.pose(current, ticks / 20f);
		if (from != null) {
			if (ticks >= BLEND_TICKS) {
				from = null;
			} else {
				pose = from.blend(pose, ticks / (float) BLEND_TICKS);
			}
		}
		return pose;
	}

	/** How many whole animation ticks have been played. */
	public int elapsed() {
		return (int) ticks;
	}

	/** Whether a non-looping animation has reached its end. */
	public boolean finished() {
		return ticks >= rig.lengthTicks(current);
	}
}
