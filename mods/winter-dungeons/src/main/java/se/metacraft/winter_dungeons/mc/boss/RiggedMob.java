package se.metacraft.winter_dungeons.mc.boss;

import se.metacraft.winter_dungeons.core.boss.KrampusShapes;
import se.metacraft.winter_dungeons.core.boss.Rig;
import se.metacraft.winter_dungeons.core.boss.RigAnimator;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A small modelled mob: to vanilla clients an illusioner (made invisible by the resource pack) with a
 * {@link RigModel} on it. It plays one action at a time, counted in animation ticks; what it does is up to the
 * subclass. Its rig needs the animations spawn, idle, walk, hurt and death. Never saved.
 */
public abstract class RiggedMob extends Monster {
	private static final int TURN = 16;
	/** The death animation plays this much faster than modelled (user, 2026-12-05: it was too slow). */
	private static final float DEATH_SPEED = 2f;

	private final Rig rig;
	private final float size;
	private final RigAnimator animator;
	private final Map<String, Integer> readyAt = new HashMap<>();
	private RigModel model;
	private Map<String, Rig.Placement> placements;
	private boolean spawning = true;
	/** The action being played, or {@code null}. */
	private String action;
	private int actionTicks;
	private int actionCount;
	private int pause = 10;
	private int hurtTicks;
	private int hurtPause;
	private int deathTicks;
	/** Foes already hit by the current action. */
	public final Set<UUID> struck = new HashSet<>();
	public ServerPlayer prey;
	public float facing;

	/** @param size 1 = as modelled */
	public RiggedMob(ServerLevel level, String rigName, float size) {
		super(EntityTypes.ILLUSIONER, level);
		this.rig = Rig.load(rigName);
		this.size = size;
		this.animator = new RigAnimator(rig, "spawn");
		xpReward = 0;
	}

	/** Call once it is in the world. */
	public void appear(ServerLevel level) {
		facing = getYRot();
		placements = rig.place(animator.tick(), facing);
		model = new RigModel(level, this, rig, size, placements);
	}

	// ---- for the kinds ----

	/** Every tick once it has appeared, until it dies. */
	protected abstract void think(ServerLevel level);

	/** One animation tick of the current action. */
	protected abstract void act(ServerLevel level, List<ServerPlayer> foes, String action, int tick);

	/** Whether it has no business here any more. */
	protected boolean isAbandoned(ServerLevel level) {
		return false;
	}

	/** Every tick while it lives. */
	protected void whileAlive(ServerLevel level) {
	}

	/** How fast its actions are played. */
	protected float actionSpeed() {
		return 1;
	}

	/** Plays this while walking about. */
	protected String moveAnimation(boolean fast) {
		return "walk";
	}

	/** Starts an action with this animation. */
	protected void begin(String action, String animation) {
		if (!action.equals(this.action)) {
			struck.clear();
		}
		this.action = action;
		actionTicks = 0;
		actionCount++;
		animator.start(animation);
	}

	protected void done(int pause) {
		action = null;
		actionCount++;
		this.pause = pause;
	}

	protected boolean over() {
		return actionTicks >= rig.lengthTicks(animator.current());
	}

	protected String animation() {
		return animator.current();
	}

	protected String action() {
		return action;
	}

	/** Plays the current action's animation ticks that are due. False if it isn't doing anything. */
	protected boolean playAction(ServerLevel level, List<ServerPlayer> foes) {
		if (action == null) {
			return false;
		}
		int count = actionCount;
		int until = animator.elapsed();
		while (count == actionCount && actionTicks < until) {
			actionTicks++;
			act(level, foes, action, actionTicks);
		}
		return true;
	}

	/** Whether the pause after its last action is over; call once per tick without an action. */
	protected boolean rested() {
		return --pause <= 0;
	}

	/** Whether this is off cooldown; saying yes starts it. */
	protected boolean ready(String what, int cooldown) {
		if (tickCount < readyAt.getOrDefault(what, 0)) {
			return false;
		}
		readyAt.put(what, tickCount + cooldown);
		return true;
	}

	protected void hold() {
		getNavigation().stop();
		setDeltaMovement(0, getDeltaMovement().y, 0);
	}

	/** Moves straight ahead this tick. */
	protected void rush(double speed) {
		getNavigation().stop();
		Vec3 way = ahead(speed);
		setDeltaMovement(way.x, getDeltaMovement().y, way.z);
	}

	protected Vec3 ahead(double distance) {
		double radians = Math.toRadians(facing);
		return new Vec3(-Math.sin(radians) * distance, 0, Math.cos(radians) * distance);
	}

	protected void facePrey(float most) {
		if (prey != null) {
			facing = KrampusShapes.turnTowards(facing,
					KrampusShapes.yawTo(prey.getX() - getX(), prey.getZ() - getZ()), most);
		}
	}

	protected double flatDistance(Entity other) {
		return Math.hypot(other.getX() - getX(), other.getZ() - getZ());
	}

	protected boolean inCone(ServerPlayer player, double reach, double halfAngle) {
		double dy = player.getY() - getY();
		return dy > -2.5 && dy < 3 && KrampusShapes.inCone(player.getX() - getX(), player.getZ() - getZ(), facing,
				reach, halfAngle, player.getBbWidth() / 2) && hasLineOfSight(player);
	}

	/** Where a bone's pivot is in the world. */
	protected Vec3 bone(String name) {
		Vector3f at = placements.get(name).pivot();
		return position().add(at.x * size, at.y * size, at.z * size);
	}

	protected void sound(ServerLevel level, String id, float volume, float pitch) {
		KrampusEffects.sound(level, position(), "minecraft:" + id, volume, pitch);
	}

	/** The model's own size, for what it throws. */
	protected float size() {
		return size;
	}

	// ---- every tick ----

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level) || isRemoved() || model == null) {
			return;
		}
		if (isAbandoned(level)) {
			discard();
			return;
		}
		if (!isDeadOrDying()) {
			turn();
			whileAlive(level);
		}
		Rig.Pose pose = animator.tick(isDeadOrDying() ? DEATH_SPEED : actionSpeed());
		hurtTicks = Math.max(0, hurtTicks - 1);
		hurtPause = Math.max(0, hurtPause - 1);
		// Every other tick: there can be many of them.
		if (tickCount % 2 == 0) {
			placements = rig.place(pose, facing);
			model.move(placements);
		}
		model.show(hurtTicks > 0, false);
	}

	private void turn() {
		Vec3 step = new Vec3(getX() - xo, 0, getZ() - zo);
		double moved = step.length();
		if (action == null && !spawning) {
			if (moved > 0.03 && prey != null && step.dot(prey.position().subtract(position())) > 0) {
				facing = KrampusShapes.turnTowards(facing, KrampusShapes.yawTo(step.x, step.z), TURN);
			} else {
				facePrey(TURN); // also while backing off
			}
			if (!(animator.current().equals("hurt") && !animator.finished())) {
				animator.keep(moved > 0.03 ? moveAnimation(moved > 0.16) : "idle");
			}
		} else {
			setYRot(facing);
		}
		setYBodyRot(facing);
		setYHeadRot(facing);
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (model == null) {
			return;
		}
		if (spawning) {
			hold();
			spawning = !animator.finished();
			return;
		}
		think(level);
	}

	// ---- damage and death ----

	/** Whether nothing ever comes of such a hit. */
	public boolean ignores(DamageSource source) {
		return spawning || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.IN_WALL)
				|| source.is(DamageTypes.CRAMMING);
	}

	/** What gets through: 1 = everything, 0 = blocked. */
	protected float lets(ServerLevel level, DamageSource source) {
		return 1;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.hurtServer(level, source, amount);
		}
		if (ignores(source)) {
			return false;
		}
		float share = lets(level, source);
		if (share <= 0 || !super.hurtServer(level, source, amount * share)) {
			return false;
		}
		hurtTicks = 5;
		if (action == null && hurtPause == 0 && !isDeadOrDying()) {
			hurtPause = 25;
			animator.start("hurt");
		}
		return true;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		action = null;
		if (model != null) {
			animator.start("death");
		}
	}

	@Override
	protected void tickDeath() {
		if (!(level() instanceof ServerLevel level) || isRemoved()) {
			return;
		}
		setDeltaMovement(0, getDeltaMovement().y, 0);
		if (++deathTicks >= Math.ceil(rig.lengthTicks("death") / DEATH_SPEED) + 2) {
			level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.5, getZ(), 15, 0.5, 0.3, 0.5, 0.05);
			remove(RemovalReason.KILLED);
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		super.remove(reason);
		if (model != null) {
			model.discard();
		}
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	@Override
	public boolean startRiding(Entity vehicle, boolean force, boolean sendEvent) {
		return false;
	}
}
