package se.metacraft.winter_dungeons.mc.boss;

import de.tomalbrc.bil.api.AnimatedEntity;
import se.metacraft.winter_dungeons.core.boss.KrampusShapes;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.mob.HitStandIn;
import se.metacraft.winter_dungeons.mc.mob.SearchTurns;
import se.metacraft.winter_dungeons.mc.model.ModelHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A small modelled mob: to vanilla clients an invisible hitbox ({@link HitStandIn}) with a
 * {@link ModelHolder} on it. It plays one action at a time, counted in animation ticks; what it does is up to the
 * subclass. Its model needs the animations spawn, idle, walk, hurt and death. Never saved.
 */
public abstract class RiggedMob extends Monster implements AnimatedEntity {
	private static final int TURN = 16;
	/** The death animation plays this much faster than modelled (user, 2026-12-05: it was too slow). */
	private static final float DEATH_SPEED = 2f;

	/** Ticks between two searches for a way, each up to {@link #SPREAD} more so that a pack doesn't search all at once. */
	private static final int SEARCH_WALKING = 6;
	private static final int SEARCH_STANDING = 3;
	/** After finding no way all there: such a search looks at the most places, and soon after finds nothing better. */
	private static final int SEARCH_NO_WAY = 20;
	private static final int SPREAD = 5;
	private static final long WARM_UP_NANOS = 400_000_000;
	/** Of the places a search looks at, enough for a few blocks: often there is only a wall to back into. */
	private static final float BACKING_SEARCH = 0.1f;

	/** Whether the way was clear to somebody who stood there. */
	private record Sight(Vec3 at, boolean clear) {
	}

	private final String modelName;
	private final float size;
	private final Map<String, Integer> readyAt = new HashMap<>();
	/** {@code null} until it has appeared. */
	private ModelHolder<RiggedMob> model;
	private boolean spawning = true;
	/** The action being played, or {@code null}. */
	private String action;
	private int actionTicks;
	private int actionCount;
	private int pause = 10;
	/** When it may next look for a way: standing, and while it is still walking. */
	private int searchAt;
	private int searchWalkingAt;
	/** The server tick of its turn to look ({@link SearchTurns}); in the past if it has none. */
	private int turnAt = -1;
	/** Whom it sees from where it is this tick, by entity id. */
	private final Map<Integer, Sight> seen = new HashMap<>();
	private int seenTick = -1;
	private Vec3 seenFrom;
	private int hurtTicks;
	private int hurtPause;
	private int deathTicks;
	/** Foes already hit by the current action. */
	public final Set<UUID> struck = new HashSet<>();
	public ServerPlayer prey;
	public float facing;

	/** @param size 1 = as modelled */
	public RiggedMob(EntityType<? extends Monster> type, ServerLevel level, String modelName, float size) {
		super(type, level);
		this.modelName = modelName;
		this.size = size;
		xpReward = 0;
	}

	/** Call once it is in the world. */
	public void appear(ServerLevel level) {
		facing = getYRot();
		// Every other tick: there can be many of them.
		model = ModelHolder.show(this, modelName, "spawn", facing, size, 2, null);
	}

	/**
	 * Loads what the first of its kind needs, so that it doesn't stop the server when it appears. Instead of adding it to
	 * the world.
	 */
	public void warmUp() {
		ModelHolder.show(this, modelName, "spawn", 0, size, 2, null);
		discard();
	}

	/**
	 * Looks for ways about the world's spawn for a moment, instead of being added to the world: the first searches after a
	 * start take many times as long as later ones, which would be felt in a fight.
	 */
	public void warmUpSearches(ServerLevel level) {
		BlockPos spawn = level.getRespawnData().pos();
		ChunkPos middle = ChunkPos.containing(spawn);
		for (int x = -1; x <= 1; x++) {
			for (int z = -1; z <= 1; z++) {
				level.getChunk(middle.x() + x, middle.z() + z);
			}
		}
		setPos(Vec3.atBottomCenterOf(ground(level, spawn)));
		setOnGround(true);
		long end = System.nanoTime() + WARM_UP_NANOS;
		for (int i = 0; System.nanoTime() < end; i++) {
			double angle = i * 2.4; // all around
			getNavigation().createPath(ground(level, spawn.offset((int) (14 * Math.cos(angle)), 0,
					(int) (14 * Math.sin(angle)))), 0);
		}
		discard();
	}

	private static BlockPos ground(ServerLevel level, BlockPos at) {
		return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
	}

	@Override
	public ModelHolder<RiggedMob> getHolder() {
		return model;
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

	/** Whether nothing can come of a whole tick now, so that only its model goes on. */
	protected boolean isResting() {
		return false;
	}

	protected boolean isSpawning() {
		return spawning;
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
		model.start(animation);
	}

	protected void done(int pause) {
		action = null;
		actionCount++;
		this.pause = pause;
	}

	protected boolean over() {
		return actionTicks >= model.length();
	}

	protected String animation() {
		return model.current();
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
		int until = model.elapsed();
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

	/** Walks to somebody; call every tick. The way there is only looked for now and then, as that is expensive. */
	protected void walkTo(Entity to, double speed) {
		if (maySearch()) {
			searched(getNavigation().moveTo(to, speed));
		}
	}

	/** Like {@link #walkTo(Entity, double)}, to a place. */
	protected void walkTo(Vec3 to, double speed) {
		if (maySearch()) {
			searched(getNavigation().moveTo(to.x, to.y, to.z, speed));
		}
	}

	/** Walks a few blocks straight away from somebody, if it can. */
	protected void backAwayFrom(Entity from, double blocks, double speed) {
		if (maySearch()) {
			Vec3 to = position().add(position().subtract(from.position()).multiply(1, 0, 1).normalize().scale(blocks));
			getNavigation().setMaxVisitedNodesMultiplier(BACKING_SEARCH);
			searched(getNavigation().moveTo(to.x, to.y, to.z, speed));
			getNavigation().resetMaxVisitedNodesMultiplier();
		}
	}

	private boolean maySearch() {
		if (tickCount < (getNavigation().isDone() ? searchAt : searchWalkingAt)) {
			return false;
		}
		int now = level().getServer().getTickCount();
		if (turnAt < now) {
			turnAt = DungeonsServer.get().searchTurns().take(now);
		}
		return turnAt == now;
	}

	private void searched(boolean found) {
		boolean allTheWay = found && getNavigation().getPath() != null && getNavigation().getPath().canReach();
		int spread = getRandom().nextInt(SPREAD);
		searchAt = tickCount + spread + (allTheWay ? SEARCH_STANDING : SEARCH_NO_WAY);
		searchWalkingAt = tickCount + spread + (allTheWay ? SEARCH_WALKING : SEARCH_NO_WAY);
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

	/** Asked several times a tick about the same player, so each answer is kept while neither has moved. */
	@Override
	public boolean hasLineOfSight(Entity target) {
		if (seenTick != tickCount || seenFrom != position()) {
			seenTick = tickCount;
			seenFrom = position();
			seen.clear();
		}
		Sight known = seen.get(target.getId());
		if (known == null || known.at() != target.position()) {
			known = new Sight(target.position(), super.hasLineOfSight(target));
			seen.put(target.getId(), known);
		}
		return known.clear();
	}

	protected boolean inCone(ServerPlayer player, double reach, double halfAngle) {
		double dy = player.getY() - getY();
		return dy > -2.5 && dy < 3 && KrampusShapes.inCone(player.getX() - getX(), player.getZ() - getZ(), facing,
				reach, halfAngle, player.getBbWidth() / 2) && hasLineOfSight(player);
	}

	/** Where a bone's pivot is in the world. */
	protected Vec3 bone(String name) {
		return model.bone(name);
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
		if (isResting()) {
			maybeAmbientSound();
		} else {
			super.tick();
		}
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
		model.tick(isDeadOrDying() ? DEATH_SPEED : actionSpeed());
		hurtTicks = Math.max(0, hurtTicks - 1);
		hurtPause = Math.max(0, hurtPause - 1);
		model.face(facing);
		model.show(hurtTicks > 0, false, false);
	}

	/** As often as vanilla's tick would. */
	private void maybeAmbientSound() {
		if (getRandom().nextInt(1000) < ambientSoundTime++) {
			ambientSoundTime = -getAmbientSoundInterval();
			playAmbientSound();
		}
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
			if (!(model.current().equals("hurt") && !model.finished())) {
				model.keep(moved > 0.03 ? moveAnimation(moved > 0.16) : "idle");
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
			spawning = !model.finished();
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
			model.start("hurt");
		}
		return true;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		action = null;
		if (model != null) {
			model.start("death");
		}
	}

	@Override
	protected void tickDeath() {
		if (!(level() instanceof ServerLevel level) || isRemoved()) {
			return;
		}
		setDeltaMovement(0, getDeltaMovement().y, 0);
		if (++deathTicks >= Math.ceil(model.length() / DEATH_SPEED) + 2) {
			level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.5, getZ(), 15, 0.5, 0.3, 0.5, 0.05);
			remove(RemovalReason.KILLED);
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
