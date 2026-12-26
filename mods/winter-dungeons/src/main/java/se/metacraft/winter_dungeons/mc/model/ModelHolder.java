package se.metacraft.winter_dungeons.mc.model;

import de.tomalbrc.bil.api.AnimatedEntity;
import de.tomalbrc.bil.core.holder.entity.simple.SimpleEntityHolder;
import de.tomalbrc.bil.core.holder.wrapper.Bone;
import de.tomalbrc.bil.core.holder.wrapper.DisplayWrapper;
import de.tomalbrc.bil.core.holder.wrapper.ItemBone;
import de.tomalbrc.bil.core.model.Animation;
import de.tomalbrc.bil.core.model.Model;
import de.tomalbrc.bil.core.model.Node;
import de.tomalbrc.bil.core.model.Pose;
import de.tomalbrc.bil.util.Utils;
import eu.pb4.polymer.virtualentity.api.attachment.EntityAttachment;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import se.metacraft.winter_dungeons.mc.mob.HitStandIn;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What players see of a mob or prop: its Blockbench model, played by Blockbench Import Library (BIL) on item displays
 * that exist only for players and ride the entity. BIL plays one tick of an animation per game tick and changes
 * animations at once; on top of that this plays them at any speed, blends from one to the next, stretches a chain and
 * says where a bone is, because the fights are timed and aimed by the animations.
 *
 * <p>The entity calls {@link #tick} (or {@link #start} and the like) when it ticks. What that comes to is taken over once
 * per game tick in {@link #onTick}; BIL then updates the displays on another thread while entities tick, so that
 * thread only reads {@link #now}.
 */
public final class ModelHolder<T extends Entity & AnimatedEntity> extends SimpleEntityHolder<T> {
	private static final int BLEND_TICKS = 4;
	private static final float VIEW_RANGE = 2f;
	private static final int NORMAL_TINT = 0xFFFFFF;
	private static final int HURT_TINT = 0xFF7070;
	private static final int IMMUNE_TINT = 0x8FB4FF;
	private static final int WARNING_TINT = 0xFF7A2A;
	/** Bones that are fire or glowing runes: always fully lit, never tinted. */
	private static final String GLOWING = "fx_";

	/**
	 * One moment of the model.
	 *
	 * @param frame  of the animation, and {@code part} of the way to the next one
	 * @param from   the shapes it blends out of ({@code blend}: 0 = still those, 1 = the animation's), or {@code null}
	 */
	private record Moment(String name, Animation animation, int frame, float part, Map<UUID, BoneShape> from, float blend,
			float facing, float stretch, Vector3f aside) {
	}

	private final float size;
	private final int every;
	/** The bone {@link #stretch} enlarges, with all that hangs on it; or {@code null}. */
	private final Node stretching;

	/** What clients hit, if the entity is a mob. */
	private final HitStandIn standIn;

	private String current;
	private float ticks;
	private Map<UUID, BoneShape> from;
	private float facing;
	private float stretch = 1;
	private Vector3f aside = new Vector3f();
	private int tint = NORMAL_TINT;
	private Moment now;
	private int ticked;

	/**
	 * @param size  1 = as modelled
	 * @param every how many ticks apart the displays are moved: more for mobs there are many of
	 * @param stretching name of the bone {@link #stretch} enlarges, or {@code null}
	 */
	private ModelHolder(T entity, Model model, String animation, float facing, float size, int every, String stretching) {
		super(entity, model);
		this.size = size;
		this.every = every;
		this.stretching = stretching == null ? null : node(stretching);
		this.current = animation;
		this.facing = facing;
		this.now = moment();
		this.standIn = entity instanceof LivingEntity mob ? HitStandIn.attach(mob) : null;
	}

	/** Shows a model on an entity that is in the world, starting with {@code animation}. It goes when the entity does. */
	public static <T extends Entity & AnimatedEntity> ModelHolder<T> show(T entity, String model, String animation,
			float facing, float size, int every, String stretching) {
		var holder = new ModelHolder<>(entity, DungeonModels.get(model), animation, facing, size, every, stretching);
		boolean ghost = model.startsWith("ghost");
		for (Bone<?> bone : holder.getBones()) {
			bone.element().setViewRange(VIEW_RANGE);
			if (ghost || bone.name().startsWith(GLOWING)) {
				bone.element().setBrightness(Brightness.FULL_BRIGHT);
			}
		}
		EntityAttachment.ofTicking(holder, entity);
		return holder;
	}

	// ---- for the entity ----

	public String current() {
		return current;
	}

	/** Keeps playing {@code animation} if it already is; otherwise starts it. */
	public void keep(String animation) {
		if (!current.equals(animation)) {
			start(animation);
		}
	}

	/** Starts {@code animation} from its beginning, blending out of what is shown now. */
	public void start(String animation) {
		animation(animation); // refuses an unknown name
		Moment last = moment();
		Map<UUID, BoneShape> shapes = new HashMap<>();
		for (Node node : model.nodeMap().values()) {
			shapes.put(node.uuid(), blended(last, node));
		}
		from = shapes;
		current = animation;
		ticks = 0;
	}

	/** Moves {@code speed} animation ticks on. */
	public void tick(float speed) {
		ticks += speed;
		if (ticks >= BLEND_TICKS) {
			from = null;
		}
	}

	/** How many whole ticks of the animation have been played. */
	public int elapsed() {
		return (int) ticks;
	}

	/** Length of the animation in ticks. */
	public int length() {
		return lastFrame(animation(current));
	}

	/** Whether a non-looping animation has reached its end; it stays there. */
	public boolean finished() {
		return ticks >= length();
	}

	public void face(float yaw) {
		facing = yaw;
	}

	/** Enlarges the stretching bone by this much. */
	public void stretch(float factor) {
		stretch = factor;
	}

	/** Pushes the whole model aside by this many blocks. */
	public void aside(Vec3 offset) {
		aside = offset.toVector3f();
	}

	/** Red while hurt, blue while nothing can hurt it, orange as a warning (displays have no hurt flash of their own). */
	public void show(boolean hurt, boolean immune, boolean warning) {
		tint = immune ? IMMUNE_TINT : hurt ? HURT_TINT : warning ? WARNING_TINT : NORMAL_TINT;
	}

	/** Where a bone's pivot is in the world. */
	public Vec3 bone(String name) {
		Vector3f at = shape(now, node(name)).translation().mul(size, new Vector3f()).rotateY(turn(now));
		return parent.position().add(at.x, at.y, at.z);
	}

	/** The way a bone points (its model's north). */
	public Vec3 direction(String name) {
		return new Vec3(rotation(now, node(name)).transform(new Vector3f(0, 0, -1)).rotateY(turn(now)));
	}

	// ---- shapes ----

	private Node node(String name) {
		for (Node node : model.nodeMap().values()) {
			if (node.name().equals(name)) {
				return node;
			}
		}
		throw new IllegalArgumentException("no bone " + name);
	}

	private Animation animation(String name) {
		Animation animation = model.animations().get(name);
		if (animation == null) {
			throw new IllegalArgumentException("no animation " + name);
		}
		return animation;
	}

	/** Its time in ticks: BIL has a frame for every tick, the first and the last included. */
	private static int lastFrame(Animation animation) {
		return animation.frames().length - 1;
	}

	private Moment moment() {
		Animation animation = animation(current);
		int last = lastFrame(animation);
		float time = animation.loopMode() == Animation.LoopMode.LOOP ? ticks % last : Math.min(ticks, last);
		int frame = (int) time;
		return new Moment(current, animation, frame, time - frame, from, ticks / BLEND_TICKS, facing, stretch, aside);
	}

	/** Minecraft's yaw: 0 = south, as the models look. */
	private static float turn(Moment moment) {
		return (float) -Math.toRadians(moment.facing);
	}

	private static Pose pose(Moment moment, int frame, Node node) {
		return moment.animation.frames()[frame].poses().get(node.uuid());
	}

	private static BoneShape blended(Moment moment, Node node) {
		return blended(moment, node, pose(moment, moment.frame, node));
	}

	private static BoneShape blended(Moment moment, Node node, Pose pose) {
		BoneShape shape = BoneShape.of(pose);
		if (moment.part > 0) {
			shape = shape.towards(BoneShape.of(pose(moment, moment.frame + 1, node)), moment.part);
		}
		return moment.from == null ? shape : moment.from.get(node.uuid()).towards(shape, moment.blend);
	}

	private BoneShape shape(Moment moment, Node node) {
		return stretched(moment, node, blended(moment, node));
	}

	/** A bone that is shrunk to nothing (fire that doesn't burn now) turns with the one it hangs on. */
	private static Quaternionf rotation(Moment moment, Node node) {
		BoneShape shape = blended(moment, node);
		return shape.isGone() && node.parent() != null
				? rotation(moment, node.parent()).mul(Utils.createQuaternion(node.transform().rotation())) : shape.rotation();
	}

	private BoneShape stretched(Moment moment, Node node, BoneShape shape) {
		if (moment.stretch != 1) {
			for (Node above = node; above != null; above = above.parent()) {
				if (above == stretching) {
					return shape.stretched(blended(moment, stretching).translation(), moment.stretch);
				}
			}
		}
		return shape;
	}

	// ---- BIL ----

	@Override
	protected void onTick() {
		String before = now.name;
		now = moment();
		if (!now.name.equals(before)) {
			getAnimator().stopAnimation(before);
		}
		if (!getAnimator().isPlaying(now.name)) {
			getAnimator().playAnimation(now.name);
		}
		// Every tick: it sets the speed, and BIL never gets to the end, where it would go back to the model's rest pose.
		getAnimator().setAnimationFrame(now.name, now.frame);
		setColor(tint);
		ticked++;
		super.onTick();
	}

	@Override
	protected void onAsyncTick() {
		if (ticked % every == 0) {
			super.onAsyncTick();
		}
	}

	@Override
	public void setColor(int color) {
		if (color == this.color) {
			return;
		}
		this.color = color;
		for (Bone<?> bone : bones) {
			if (bone instanceof ItemBone item && !bone.name().startsWith(GLOWING)) {
				item.updateColor(color);
			}
		}
	}

	/** The first thing a player sees is where the animation is, not the rest pose. */
	@Override
	public void initializeDisplay(DisplayWrapper<?> display) {
		updateElement(null, display, pose(now, now.frame, display.node()));
	}

	@Override
	protected void applyPose(ServerPlayer player, Pose pose, DisplayWrapper<?> display) {
		Moment moment = now;
		BoneShape shape = stretched(moment, display.node(), blended(moment, display.node(), pose));
		Vector3f translation = shape.translation().mul(size, new Vector3f()).rotateY(turn(moment)).add(moment.aside);
		var element = display.element();
		element.setTranslation(player, translation);
		element.setLeftRotation(player, new Quaternionf().rotationY(turn(moment)).mul(shape.left()));
		element.setScale(player, shape.scale().mul(size, new Vector3f()));
		element.setRightRotation(player, shape.right());
		element.startInterpolationIfDirty(player);
	}

	/** Clients show critical hits on the mob they hit, and only a mob there understands a mob's events. */
	@Override
	public int getCritParticleId() {
		return standIn == null ? super.getCritParticleId() : standIn.id();
	}

	@Override
	public int getEntityEventId() {
		return getCritParticleId();
	}

	/** Never culled: the models reach far out of their entity's box. */
	@Override
	protected void updateCullingBox() {
	}
}
