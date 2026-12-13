package se.metacraft.winter_dungeons.mc.boss;

import se.metacraft.winter_dungeons.core.boss.BossScaling;
import se.metacraft.winter_dungeons.core.boss.HitWindows;
import se.metacraft.winter_dungeons.core.boss.KrampusAttack;
import se.metacraft.winter_dungeons.core.boss.KrampusBrain;
import se.metacraft.winter_dungeons.core.boss.KrampusCharge;
import se.metacraft.winter_dungeons.core.boss.KrampusPhase;
import se.metacraft.winter_dungeons.core.boss.KrampusRecharge;
import se.metacraft.winter_dungeons.core.boss.KrampusShapes;
import se.metacraft.winter_dungeons.core.boss.KrampusStats;
import se.metacraft.winter_dungeons.core.boss.KrampusTarget;
import se.metacraft.winter_dungeons.core.boss.MinionKind;
import se.metacraft.winter_dungeons.core.boss.MobScaling;
import se.metacraft.winter_dungeons.core.boss.Rig;
import se.metacraft.winter_dungeons.core.boss.RigAnimator;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.minion.KrampusMinion;
import se.metacraft.winter_dungeons.mc.minion.KrampusMinions;
import se.metacraft.winter_dungeons.mc.minion.MinionHost;
import se.metacraft.winter_dungeons.mc.run.Participants;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.SmashedBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Krampus, the Boss (SPEC.md section 15). A server-only mob: vanilla clients get an illusioner, which the
 * resource pack makes invisible, as the hitbox, and see {@link RigModel} riding it. It isn't saved; its chunk
 * is kept loaded while its Run is active. Which attack comes next is decided by {@link KrampusBrain}; this class
 * plays it out against the animation's timing (tick numbers below match the Blockbench animations).
 */
public final class KrampusBoss extends Monster implements MinionHost {
	public static final String NAME = "Krampus";

	private enum State { SPAWN, HUNT, ATTACK, CHARGING, STUNNED, RETURN, RECHARGE, RAGE, DYING }

	private static final double SCALE = 2.15;
	private static final double SIGHT = 80;
	private static final int TURN = 14;
	private static final String CHAIN = "chain1";
	/** How much longer the chain gets while he whips with it. */
	private static final float CHAIN_STRETCH = 1.6f;
	private static final double WHIP_REACH = 7.5;
	private static final double WHIP_HALF_ANGLE = 120;
	private static final double FIRE_REACH = 16;
	/** Tick of the charge wind-up (of 24) from which he no longer aims. */
	private static final int CHARGE_LOCK = 15;
	/** The wind-up plays slower than animated, so it is seen coming. */
	private static final float WIND_UP_SPEED = 0.7f;
	private static final float RAGE_WIND_UP_SPEED = 0.95f;
	/** How far his horns reach in front of his middle. */
	private static final double HORNS = 1.7;
	/** Closer than this to his target he no longer bends while charging. */
	private static final double CHARGE_STRAIGHT = 6;
	/** Frost added by one Krampusnacht hit (it thaws 2 per tick; 140 and above is fully frozen), and its limit. */
	private static final int FROST = 240;
	private static final int MOST_FROST = 480;
	private static final ResourceKey<DamageType> CHARGE_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "krampus_charge"));
	/** Wall-stunned: hits hurt this much more. */
	private static final float STUNNED_DAMAGE = 1.5f;
	/** Until Krampusnacht has begun, hits can't take him below this share of his health. */
	private static final float RAGE_FLOOR = 0.15f;
	private static final int DEATH_TICKS = 80;
	/** Further than this from his spawn point he charges back to it, if the way is free; otherwise he walks. */
	private static final double CHARGE_HOME = 8;
	private static final double WALK_HOME_SPEED = 1.3;
	/** If he hasn't got back by then (the way is blocked), he appears there. */
	private static final int RETURN_TICKS = 200;
	/** The Bell's shockwaves come this much slower than animated, so that each one is a jump of its own. */
	private static final float WAVE_SPEED = 0.66f;
	/** Tick of the Bell animation at which the first wave starts. */
	private static final int FIRST_WAVE = 26;
	/** How long a hit shows, and the part of it in which he isn't red: so that every hit is a flash of its own. */
	private static final int FLASH_TICKS = 5;
	private static final int FLASH_PAUSE = 2;
	/** How far a hit knocks the model aside, per point of damage, and at most. */
	private static final double JOLT = 0.02;
	private static final double MOST_JOLT = 0.3;

	private final UUID runId;
	private final double damageTaken;
	private final MobScaling minionScaling;
	private final int fewestMinions;
	private final KrampusBrain brain;
	private final RigAnimator animator;
	private final KrampusEffects effects = new KrampusEffects(this);
	private final ServerBossEvent bar;
	private final List<KrampusMinion> minions = new ArrayList<>();
	private final KrampusProps props = new KrampusProps();
	/** Until when a Cursed Carol makes him stronger. */
	private int empoweredUntil;
	/** Players already hit by the current sweep or charge. */
	private final Set<UUID> struck = new HashSet<>();
	private final Map<UUID, Integer> scorchedAt = new HashMap<>();

	private RigModel model;
	private KrampusHitbox hitbox;
	private Map<String, Rig.Placement> placements;
	private State state = State.SPAWN;
	private int stateTicks;
	private KrampusAttack attack;
	private KrampusAttack forced;
	private KrampusPhase phase = KrampusPhase.HUNT;
	private boolean raging;
	private int pause = 20;
	private ServerPlayer prey;
	private int preyTicks;
	/** Where he visibly looks, and the line his attacks follow. */
	private float facing;
	private int hurtTicks;
	private boolean flashAgain;
	private int hurtPause;
	private final HitWindows hitWindows = new HitWindows();
	/** How far hits have just knocked the model aside. */
	private Vec3 jolt = Vec3.ZERO;
	/** His spawn point: the only place he summons from, and where he stays while minions live. */
	private Vec3 home = Vec3.ZERO;
	/** He means to use the Naughty Sack as soon as he is home. */
	private boolean summoning;
	/** Ticks spent on the way home. */
	private int returnTicks;
	/** This charge goes home instead of at his target; and he already tried one for this summoning. */
	private boolean chargingHome;
	private boolean chargedHome;
	private Vec3 chargeFrom = Vec3.ZERO;
	private Vec3 lastCharge = Vec3.ZERO;
	private KrampusCharge charge;
	private final KrampusRecharge recharge = new KrampusRecharge();
	private int blockedTicks;
	private List<Vec3> landings = List.of();
	/** Who comes out of the sack at each landing. */
	private List<MinionKind> squad = List.of();
	/** How many of them are out. */
	private int landed;
	private boolean reallyDying;
	/** Second charge right after a miss: only once. */
	private boolean chargedAgain;
	private float stretch = 1;

	public KrampusBoss(ServerLevel level, UUID runId, BossScaling scaling, MobScaling minionScaling) {
		super(EntityTypes.ILLUSIONER, level);
		this.runId = runId;
		this.minionScaling = minionScaling;
		this.fewestMinions = scaling.minions();
		this.damageTaken = KrampusStats.damageTaken(scaling);
		this.brain = new KrampusBrain(getRandom()::nextInt);
		this.animator = new RigAnimator(rig(), "spawn");
		this.bar = new ServerBossEvent(UUID.randomUUID(),
				Component.literal(NAME).withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
				BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_6);
		KrampusMinions.set(this, Attributes.MAX_HEALTH, KrampusStats.BASE_HEALTH);
		KrampusMinions.set(this, Attributes.ATTACK_DAMAGE, KrampusStats.BASE_DAMAGE);
		KrampusMinions.set(this, Attributes.MOVEMENT_SPEED, phase.speed());
		KrampusMinions.set(this, Attributes.FOLLOW_RANGE, SIGHT);
		KrampusMinions.set(this, Attributes.KNOCKBACK_RESISTANCE, 1);
		KrampusMinions.set(this, Attributes.STEP_HEIGHT, 1.25);
		KrampusMinions.set(this, Attributes.SCALE, SCALE);
		setCustomName(Component.literal(NAME));
		xpReward = 0;
	}

	static Rig rig() {
		return Rig.load("krampus");
	}

	/** Call once he is in the world: the model rides him. */
	public void appear(ServerLevel level) {
		facing = getYRot();
		home = position();
		placements = rig().place(animator.tick(), facing);
		model = new RigModel(level, this, rig(), 1f, placements);
		hitbox = new KrampusHitbox(level, this);
		level.addFreshEntity(hitbox);
		KrampusEffects.sound(level, position(), "minecraft:entity.ender_dragon.growl", 3f, 0.6f);
	}

	// ---- every tick ----

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level) || isRemoved() || model == null) {
			return;
		}
		if (tickCount % 20 == 1) {
			// Nobody may be near him for a while (everyone fell back): his chunk must not unload.
			level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, chunkPosition(), 2);
			DungeonsServer dungeons = DungeonsServer.current();
			if (dungeons == null || !dungeons.runs().isActive(runId)) {
				vanish(level);
				return;
			}
		}
		List<ServerPlayer> foes = foes(level);
		if (minions.removeIf(m -> m.isRemoved() || m.isDeadOrDying()) && minions.isEmpty()) {
			brain.minionsDied(tickCount);
			KrampusEffects.sound(level, position(), "minecraft:block.beacon.deactivate", 2f, 0.6f);
			KrampusEffects.sound(level, position(), "minecraft:entity.ravager.hurt", 2f, 0.6f);
		}
		effects.tick(level, foes, watchers(level));
		props.tick(level, foes);
		if (tickCount % 10 == 0) {
			updateBar(level);
		}
		if (state != State.DYING) {
			bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0f, 1f)); // every hit shows at once
		}
		turnModel();
		stretch += Mth.clamp(stretchNow() - stretch, -0.3f, 0.3f);
		placements = rig().place(animator.tick(playbackSpeed()), facing, CHAIN, stretch);
		model.move(placements, jolt.toVector3f());
		jolt = jolt.lengthSqr() < 1e-4 ? Vec3.ZERO : jolt.scale(0.6);
		if (hurtTicks > 0 && --hurtTicks == 0 && flashAgain) {
			flashAgain = false;
			hurtTicks = FLASH_TICKS;
		}
		boolean windingUp = state == State.ATTACK && attack == KrampusAttack.CHARGE;
		model.show(hurtTicks > FLASH_PAUSE, sacking() || guarded(), windingUp && (stateTicks >= CHARGE_LOCK || tickCount % 8 < 4));
		if (guarded() && tickCount % 5 == 0) {
			level.sendParticles(ParticleTypes.ENCHANT, getX(), getY() + 2.5, getZ(), 6, 1, 1.3, 1, 0.2);
		}
		if (empowered() && tickCount % 6 == 0) {
			level.sendParticles(ParticleTypes.NOTE, getX(), getY() + 4.5, getZ(), 2, 0.8, 0.3, 0.8, 1);
		}
		if (hurtPause > 0) {
			hurtPause--;
		}
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (model == null) {
			return;
		}
		stateTicks++;
		List<ServerPlayer> foes = foes(level);
		choosePrey(foes);
		updatePhase(level);
		switch (state) {
			case SPAWN -> tickSpawn(level, foes);
			case HUNT -> tickHunt(level);
			case ATTACK -> playAttack(level, foes);
			case CHARGING -> tickCharging(level, foes);
			case STUNNED -> {
				hold();
				if (stateTicks % 4 == 0) {
					level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 4, getZ(), 4, 0.5, 0.2, 0.5, 0.05);
				}
				if (animator.finished()) {
					hunt();
				}
			}
			case RETURN -> tickReturn(level);
			case RECHARGE -> tickRecharge(level);
			case RAGE -> tickRage(level, foes);
			case DYING -> tickDying(level);
		}
	}

	private float playbackSpeed() {
		return switch (state) {
			case ATTACK -> attack == KrampusAttack.CHARGE ? raging ? RAGE_WIND_UP_SPEED : WIND_UP_SPEED
					: attack == KrampusAttack.BELL_OF_TERROR && stateTicks >= FIRST_WAVE ? WAVE_SPEED
					: phase.attackSpeed() * (empowered() ? 1.15f : 1);
			case CHARGING -> (float) Math.max(0.4, charge.force());
			default -> 1;
		};
	}

	private void enter(State next, String animation) {
		state = next;
		stateTicks = 0;
		struck.clear();
		animator.start(animation);
	}

	private void hunt() {
		state = State.HUNT;
		stateTicks = 0;
		pause = phase.pauseTicks();
	}

	private void hold() {
		getNavigation().stop();
		setDeltaMovement(0, getDeltaMovement().y, 0);
	}

	/** Attack damage x factor. */
	float hit(double factor) {
		return (float) (getAttributeValue(Attributes.ATTACK_DAMAGE) * factor * (empowered() ? 1.25 : 1));
	}

	private boolean empowered() {
		return tickCount < empoweredUntil;
	}

	/** A Cursed Carol reaches him. */
	void empower(int ticks) {
		empoweredUntil = tickCount + ticks;
	}

	@Override
	public boolean isGone() {
		return isRemoved();
	}

	@Override
	public List<ServerPlayer> foesOf(KrampusMinion minion, ServerLevel level) {
		return foes(level);
	}

	@Override
	public Optional<Vec3> home() {
		return Optional.of(position());
	}

	@Override
	public LivingEntity blamedFor(KrampusMinion minion) {
		return this;
	}

	@Override
	public void empower(KrampusMinion singer, double reach, int ticks) {
		MinionHost.super.empower(singer, reach, ticks);
		if (distanceTo(singer) < reach) {
			empower(ticks);
		}
	}

	@Override
	public KrampusProps props() {
		return props;
	}

	@Override
	public List<KrampusMinion> minions() {
		return minions;
	}

	// ---- players ----

	private Optional<Run> run() {
		DungeonsServer dungeons = DungeonsServer.current();
		return dungeons == null ? Optional.empty()
				: dungeons.runs().all().stream().filter(r -> r.id().equals(runId)).findFirst();
	}

	/** Living Participants he can fight. */
	List<ServerPlayer> foes(ServerLevel level) {
		return run().map(run -> Participants.living(level.getServer(), run).stream()
				.filter(p -> p.level() == level && p.isAlive() && distanceTo(p) < SIGHT)
				.filter(p -> p.gameMode() == GameType.SURVIVAL || p.gameMode() == GameType.ADVENTURE)
				.toList()).orElse(List.of());
	}

	/** Participants who see the fight, fallen ones included. */
	private List<ServerPlayer> watchers(ServerLevel level) {
		return run().map(run -> Participants.online(level.getServer(), run).stream()
				.filter(p -> p.level() == level && distanceTo(p) < SIGHT).toList()).orElse(List.of());
	}

	/** Usually the nearest foe ({@link KrampusTarget}); he sticks to one for a while. */
	private void choosePrey(List<ServerPlayer> foes) {
		if (prey != null && foes.contains(prey) && --preyTicks > 0) {
			return;
		}
		preyTicks = 60;
		if (foes.isEmpty()) {
			prey = null;
		} else {
			prey = foes.stream().sorted((a, b) -> Double.compare(distanceToSqr(a), distanceToSqr(b)))
					.skip(KrampusTarget.choose(foes.size(), raging, getRandom()::nextInt)).findFirst().orElse(null);
		}
	}

	private double flatDistance(Entity other) {
		return Math.hypot(other.getX() - getX(), other.getZ() - getZ());
	}

	private boolean level(Entity other) {
		double dy = other.getY() - getY();
		return dy > -3 && dy < 4.5;
	}

	private boolean inReach(ServerPlayer player, float yaw, double reach, double halfAngle) {
		return level(player) && KrampusShapes.inCone(player.getX() - getX(), player.getZ() - getZ(), yaw, reach,
				halfAngle, player.getBbWidth() / 2);
	}

	private void updateBar(ServerLevel level) {
		String title = raging ? NAME + " – Krampusnacht" : NAME;
		if (guarded()) {
			bar.setName(Component.literal(title + " – kill his minions! (" + minions.size() + ")")
					.withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
		} else {
			bar.setName(Component.literal(title).withStyle(raging ? ChatFormatting.DARK_RED : ChatFormatting.RED,
					ChatFormatting.BOLD));
		}
		// The phase is the bar's colour; the resource pack marks on it where the next ones begin.
		bar.setColor(switch (phase) {
			case HUNT -> BossEvent.BossBarColor.YELLOW;
			case BELLS -> BossEvent.BossBarColor.RED;
			case KRAMPUSNACHT -> BossEvent.BossBarColor.PURPLE;
		});
		List<ServerPlayer> watching = watchers(level);
		for (ServerPlayer player : List.copyOf(bar.getPlayers())) {
			if (!watching.contains(player)) {
				bar.removePlayer(player);
			}
		}
		watching.forEach(bar::addPlayer);
	}

	// ---- facing ----

	private void face(Entity target, float most) {
		facing = KrampusShapes.turnTowards(facing,
				KrampusShapes.yawTo(target.getX() - getX(), target.getZ() - getZ()), most);
	}

	private void turnModel() {
		if (state == State.HUNT || state == State.RETURN) {
			Vec3 step = new Vec3(getX() - xo, 0, getZ() - zo);
			boolean walking = step.lengthSqr() > 4e-4;
			if (walking) {
				facing = KrampusShapes.turnTowards(facing, KrampusShapes.yawTo(step.x, step.z), TURN + 3);
			} else if (prey != null) {
				face(prey, TURN);
			}
			if (hurtPause > 0 && animator.current().equals("hurt") && !animator.finished() && !walking) {
				return;
			}
			animator.keep(walking ? raging ? "walk_rage" : "walk" : raging ? "idle_rage" : "idle");
		} else {
			setYRot(facing);
		}
		setYBodyRot(facing);
		setYHeadRot(facing);
	}

	private Vec3 ahead(double distance) {
		double radians = Math.toRadians(facing);
		return new Vec3(-Math.sin(radians) * distance, 0, Math.cos(radians) * distance);
	}

	/** Where a bone's pivot is in the world. */
	private Vec3 bone(String name) {
		Vector3f at = placements.get(name).pivot();
		return position().add(at.x, at.y, at.z);
	}

	/** The way a bone points (its model's north). */
	private Vec3 boneDirection(String name) {
		// The placement includes an item display's half turn, so the model's north is +Z here.
		Vector3f to = placements.get(name).rotation().transform(new Vector3f(0, 0, 1));
		return new Vec3(to.x, to.y, to.z);
	}

	// ---- phases ----

	private void updatePhase(ServerLevel level) {
		if (state == State.SPAWN || state == State.DYING || state == State.RAGE) {
			return;
		}
		KrampusPhase next = phase.at(getHealth() / getMaxHealth());
		if (next == phase) {
			return;
		}
		phase = next;
		KrampusMinions.set(this, Attributes.MOVEMENT_SPEED, phase.speed());
		if (phase == KrampusPhase.KRAMPUSNACHT) {
			hold();
			chargingHome = false;
			enter(State.RAGE, "krampusnacht");
		} else {
			forced = KrampusAttack.BELL_OF_TERROR;
			KrampusEffects.sound(level, position(), "minecraft:entity.ravager.roar", 2.5f, 0.6f);
			KrampusEffects.sound(level, position(), "minecraft:entity.evoker.celebrate", 2.5f, 0.5f);
		}
	}

	private void tickSpawn(ServerLevel level, List<ServerPlayer> foes) {
		hold();
		if (stateTicks == 2) {
			KrampusEffects.sound(level, position(), "minecraft:item.mace.smash_air", 3f, 0.5f);
		} else if (stateTicks == 11) {
			KrampusEffects.sound(level, position(), "minecraft:entity.generic.explode", 2f, 0.6f);
			KrampusEffects.sound(level, position(), "minecraft:item.mace.smash_ground_heavy", 2f, 0.6f);
			slam(level, foes, 7, 0.9);
		} else if (stateTicks == 34) {
			KrampusEffects.sound(level, position(), "minecraft:entity.ravager.roar", 3f, 0.5f);
		}
		if (animator.finished()) {
			home = position(); // where he landed
			hunt();
		}
	}

	/** Ground dust and a shove, without damage. */
	private void slam(ServerLevel level, List<ServerPlayer> foes, double reach, double strength) {
		BlockState floor = level.getBlockState(blockPosition().below());
		if (!floor.isAir()) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, floor),
					getX(), getY() + 0.2, getZ(), 120, 2.5, 0.2, 2.5, 0.2);
		}
		level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 60, 2, 0.1, 2, 0.15);
		for (ServerPlayer player : foes) {
			if (level(player) && flatDistance(player) < reach) {
				KrampusEffects.throwBack(player, position(), strength, 0.45);
			}
		}
	}

	private void tickRage(ServerLevel level, List<ServerPlayer> foes) {
		hold();
		if (stateTicks == 4) {
			KrampusEffects.sound(level, position(), "minecraft:entity.warden.roar", 3f, 0.6f);
			KrampusEffects.sound(level, position(), "minecraft:entity.warden.sonic_charge", 3f, 0.5f);
		} else if (stateTicks == 30) {
			raging = true;
			KrampusEffects.sound(level, position(), "minecraft:entity.lightning_bolt.thunder", 4f, 0.7f);
			KrampusEffects.sound(level, position(), "minecraft:entity.wither.spawn", 2f, 0.6f);
			KrampusEffects.sound(level, position(), "minecraft:entity.elder_guardian.curse", 2f, 0.6f);
			slam(level, foes, 9, 1.3);
			level.sendParticles(ParticleTypes.FLAME, getX(), getY() + 2, getZ(), 150, 1, 1.5, 1, 0.3);
			effects.startStorm();
			bar.setDarkenScreen(true);
			bar.setCreateWorldFog(true);
			foes.forEach(this::freeze);
		}
		if (animator.finished()) {
			raging = true;
			summoning = minions.isEmpty();
			hunt();
		}
	}

	// ---- hunting ----

	private void tickHunt(ServerLevel level) {
		if (guarded()) {
			tickGuard(level);
			return;
		}
		if (prey == null) {
			hold();
			return;
		}
		if (summoning) {
			hold();
			enter(State.RETURN, raging ? "walk_rage" : "walk");
			return;
		}
		double distance = flatDistance(prey);
		if (distance > 2.6) {
			if (stateTicks % 8 == 1 || getNavigation().isDone()) {
				getNavigation().moveTo(prey, 1.0);
			}
		} else {
			hold();
		}
		Optional<KrampusAttack> next = --pause > 0 ? Optional.empty()
				: forced != null ? Optional.of(forced)
				: brain.choose(new KrampusBrain.Situation(phase, distanceTo(prey), getSensing().hasLineOfSight(prey),
						minions.size()), tickCount);
		if (next.isPresent()) {
			if (next.get() == forced) {
				brain.used(forced, tickCount);
				forced = null;
			}
			if (next.get() == KrampusAttack.NAUGHTY_SACK) {
				summoning = true; // he goes home first
				return;
			}
			begin(next.get());
		} else if (brain.claws(distance, tickCount) && level(prey)) {
			begin(KrampusAttack.BASIC);
		}
	}

	/** While minions live he stands on his spawn point; all he does is ring the Bell now and then. */
	private void tickGuard(ServerLevel level) {
		hold();
		double nearest = foes(level).stream().mapToDouble(this::distanceTo).min().orElse(Double.MAX_VALUE);
		if (--pause <= 0) {
			brain.choose(new KrampusBrain.Situation(phase, nearest, true, minions.size()), tickCount)
					.ifPresent(this::begin);
		}
	}

	/** On his way to his spawn point, to summon there: charges if it is far and the way is free, otherwise walks. */
	private void tickReturn(ServerLevel level) {
		returnTicks++;
		Vec3 way = home.subtract(position()).multiply(1, 0, 1);
		double left = way.length();
		if (left < 0.15 && Math.abs(home.y - getY()) < 3) {
			hold();
			summoning = false;
			chargedHome = false;
			returnTicks = 0;
			begin(KrampusAttack.NAUGHTY_SACK);
			return;
		}
		if (returnTicks > RETURN_TICKS) {
			hold();
			returnTicks = 0;
			puff(level);
			teleportTo(home.x, home.y, home.z);
			puff(level);
			KrampusEffects.sound(level, home, "minecraft:entity.illusioner.mirror_move", 2f, 0.5f);
			return;
		}
		if (left > CHARGE_HOME && !chargedHome && wayHomeFree(level)) {
			chargedHome = true;
			chargingHome = true;
			begin(KrampusAttack.CHARGE);
			return;
		}
		if (left < 1.8) {
			// The path only ends near it: the last steps exactly onto it.
			getNavigation().stop();
			Vec3 step = way.scale(Math.min(1, 0.25 / left));
			setDeltaMovement(step.x, getDeltaMovement().y, step.z);
		} else if (stateTicks % 8 == 1 || getNavigation().isDone()) {
			getNavigation().moveTo(home.x, home.y, home.z, WALK_HOME_SPEED);
		}
	}

	private boolean wayHomeFree(ServerLevel level) {
		return Math.abs(home.y - getY()) < 2 && level.clip(new ClipContext(position().add(0, 1.6, 0),
				home.add(0, 1.6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
	}

	private void faceHome(float most) {
		facing = KrampusShapes.turnTowards(facing, KrampusShapes.yawTo(home.x - getX(), home.z - getZ()), most);
	}

	private double flatHome() {
		return home.subtract(position()).horizontalDistance();
	}

	private void begin(KrampusAttack chosen) {
		attack = chosen;
		if (level() instanceof ServerLevel level) {
			switch (chosen) {
				case CHAIN_WHIP, FIRE_WHIP -> KrampusEffects.sound(level, position(), "minecraft:entity.hoglin.angry", 2f, 0.5f);
				case HELLFIRE_BREATH -> KrampusEffects.sound(level, position(), "minecraft:entity.zoglin.angry", 2f, 0.5f);
				case BELL_OF_TERROR -> KrampusEffects.sound(level, position(), "minecraft:entity.warden.angry", 2f, 0.6f);
				case NAUGHTY_SACK -> KrampusEffects.sound(level, position(), "minecraft:entity.witch.celebrate", 2f, 0.5f);
				case CHARGE -> KrampusEffects.sound(level, position(), "minecraft:entity.polar_bear.warning", 2.5f, 0.5f);
				case BASIC -> KrampusEffects.sound(level, position(), "minecraft:entity.hoglin.attack", 1.2f, 0.6f);
			}
		}
		hold();
		enter(State.ATTACK, chosen.animation(raging));
	}

	// ---- attacks ----

	/** Attacks play faster than animated: runs every animation tick that passed, so none is skipped. */
	private void playAttack(ServerLevel level, List<ServerPlayer> foes) {
		stateTicks--; // counted below, in animation ticks
		while (state == State.ATTACK && stateTicks < animator.elapsed()) {
			stateTicks++;
			tickAttack(level, foes);
		}
	}

	private void tickAttack(ServerLevel level, List<ServerPlayer> foes) {
		if (attack != KrampusAttack.BASIC) {
			hold();
		}
		switch (attack) {
			case BASIC -> tickClaws(level, foes);
			case CHAIN_WHIP -> tickChainWhip(level, foes);
			case FIRE_WHIP -> tickFireWhip(level, foes);
			case NAUGHTY_SACK -> tickSack(level);
			case HELLFIRE_BREATH -> tickBreath(level, foes);
			case BELL_OF_TERROR -> tickBell(level);
			case CHARGE -> tickChargeStart(level);
		}
		if (state == State.ATTACK && stateTicks >= rig().lengthTicks(animator.current())) {
			if (attack == KrampusAttack.NAUGHTY_SACK) {
				land(level, landings.size() - landed); // whoever isn't out yet
			}
			if (attack == KrampusAttack.NAUGHTY_SACK && recharge.worthwhile(minions.size())) {
				recharge.begin();
				enter(State.RECHARGE, raging ? "recharge_start_rage" : "recharge_start");
				return;
			}
			int left = pause;
			hunt();
			if (attack == KrampusAttack.BASIC) {
				pause = left; // clawing doesn't delay the next special attack
			}
		}
	}

	/** While any of his minions lives, nothing can hurt him. */
	private boolean guarded() {
		return !minions.isEmpty() && state != State.DYING;
	}

	/** Whether players are told that nothing can hurt him and what to do about it. */
	public boolean announcesGuard() {
		return guarded() || sacking();
	}

	private boolean sacking() {
		return state == State.ATTACK && attack == KrampusAttack.NAUGHTY_SACK;
	}

	private float stretchNow() {
		if (state != State.ATTACK) {
			return 1;
		}
		boolean out = attack == KrampusAttack.CHAIN_WHIP && stateTicks >= 13 && stateTicks <= 25
				|| attack == KrampusAttack.FIRE_WHIP && stateTicks >= 9 && stateTicks <= 31;
		return out ? CHAIN_STRETCH : 1;
	}

	/** One hit of his: in Krampusnacht it freezes too. */
	boolean strike(ServerLevel level, ServerPlayer player, float damage) {
		boolean hurt = player.hurtServer(level, damageSources().mobAttack(this), damage);
		if (hurt && raging) {
			freeze(player);
		}
		return hurt;
	}

	/** Like powder snow: frosted screen, slowed, then frost damage. Leather armour protects, and fire thaws. */
	private void freeze(ServerPlayer player) {
		if (player.canFreeze()) {
			player.clearFire(); // vanilla thaws whoever burns
			if (level() instanceof ServerLevel level) {
				KrampusEffects.sound(level, player.position(), "minecraft:entity.player.hurt_freeze", 1f, 0.8f);
				KrampusEffects.sound(level, player.position(), "minecraft:block.glass.break", 0.7f, 1.4f);
			}
			player.setTicksFrozen(Math.min(player.getTicksFrozen() + FROST, MOST_FROST));
		}
	}

	/** Stands still and heals off his living minions; nothing can hurt him meanwhile, but his minions can be killed. */
	private void tickRecharge(ServerLevel level) {
		hold();
		String suffix = raging ? "_rage" : "";
		String end = "recharge_end" + suffix;
		if (animator.current().equals(end)) {
			if (animator.finished()) {
				hunt();
			}
			return;
		}
		if (animator.current().equals("recharge_start" + suffix)) {
			if (stateTicks == 4) {
				KrampusEffects.sound(level, position(), "minecraft:block.beacon.activate", 2f, 0.6f);
			}
			if (!animator.finished()) {
				return;
			}
			animator.start("recharge_loop" + suffix);
		}
		double heal = recharge.tick(minions.size());
		setHealth((float) Math.min(getMaxHealth(), getHealth() + heal * getMaxHealth()));
		if (stateTicks % 3 == 0) {
			// Life streams from every minion to the sack.
			Vec3 sack = bone("sack").add(0, 0.5, 0);
			for (KrampusMinion minion : minions) {
				Vec3 from = minion.position().add(0, 1, 0);
				Vec3 at = from.lerp(sack, (stateTicks % 24) / 24.0);
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y, at.z, 3, 0.15, 0.15, 0.15, 0);
				level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y, at.z, 2, 0.1, 0.1, 0.1, 0.01);
			}
		}
		if (stateTicks % 16 == 0) {
			KrampusEffects.sound(level, position(), "minecraft:entity.warden.heartbeat", 2.5f, 0.8f);
		}
		if (stateTicks % 24 == 0) {
			KrampusEffects.sound(level, position(), "minecraft:particle.soul_escape", 2f, 0.6f);
			level.sendParticles(ParticleTypes.HEART, getX(), getY() + 3.5, getZ(), 4, 0.8, 0.6, 0.8, 0);
			KrampusEffects.sound(level, position(), "minecraft:block.beacon.ambient", 2f, 0.7f);
		}
		if (recharge.over(minions.size()) || getHealth() >= getMaxHealth()) {
			animator.start(end);
			KrampusEffects.sound(level, position(), "minecraft:block.beacon.deactivate", 2f, 0.7f);
			KrampusEffects.sound(level, position(), "minecraft:entity.ravager.roar", 2f, 0.7f);
		}
	}

	private void tickClaws(ServerLevel level, List<ServerPlayer> foes) {
		int hitAt = raging ? 6 : 8;
		getNavigation().stop();
		if (prey != null && stateTicks < hitAt) {
			face(prey, TURN);
		}
		// Steps into the swipe.
		double step = stateTicks >= hitAt - 4 && stateTicks <= hitAt && prey != null && flatDistance(prey) > 1.8 ? 0.4 : 0;
		Vec3 way = ahead(step);
		setDeltaMovement(way.x, getDeltaMovement().y, way.z);
		if (stateTicks == hitAt - 2) {
			KrampusEffects.sound(level, position(), "minecraft:entity.player.attack.sweep", 1.5f, 0.7f);
		}
		if (stateTicks >= hitAt && stateTicks <= hitAt + 2) {
			for (ServerPlayer player : foes) {
				if (inReach(player, facing, 4.6, 80) && hasLineOfSight(player) && struck.add(player.getUUID())
						&& strike(level, player, hit(0.7))) {
					KrampusEffects.throwBack(player, position(), 0.45, 0.25);
					KrampusEffects.sound(level, position(), "minecraft:entity.ravager.attack", 1.2f, 0.9f);
					KrampusEffects.sound(level, player.position(), "minecraft:entity.player.attack.crit", 1.2f, 0.6f);
				}
			}
		}
	}

	private void tickChainWhip(ServerLevel level, List<ServerPlayer> foes) {
		if (stateTicks < 18 && prey != null) {
			face(prey, TURN);
		}
		if (stateTicks == 6) {
			KrampusEffects.sound(level, position(), "minecraft:block.chain.place", 2f, 0.5f);
			KrampusEffects.sound(level, position(), "minecraft:item.armor.equip_chain", 2f, 0.5f);
		} else if (stateTicks == 12) {
			KrampusEffects.sound(level, position(), "minecraft:block.chain.hit", 2f, 0.5f);
		} else if (stateTicks == 18) {
			KrampusEffects.sound(level, position(), "minecraft:entity.player.attack.sweep", 2f, 0.5f);
			KrampusEffects.sound(level, position(), "minecraft:block.chain.break", 2f, 0.6f);
			KrampusEffects.sound(level, position(), "minecraft:item.trident.throw", 2f, 0.5f);
		}
		if (stateTicks >= 17 && stateTicks <= 24) {
			chainTrail(level, false);
			sweepTrail(level, (stateTicks - 17) / 7.0, false);
		}
		if (stateTicks >= 19 && stateTicks <= 23) {
			sweep(level, foes, WHIP_REACH, WHIP_HALF_ANGLE, 1.0, false);
		}
	}

	private void chainTrail(ServerLevel level, boolean burning) {
		for (String link : List.of("chain2", "chain3", "chain4")) {
			Vec3 at = bone(link);
			level.sendParticles(burning ? ParticleTypes.FLAME : ParticleTypes.CRIT, at.x, at.y, at.z, burning ? 4 : 2,
					0.15, 0.15, 0.15, 0.02);
		}
	}

	/** Shows how far a sweep reaches, from his right ({@code done} 0) to his left (1). */
	private void sweepTrail(ServerLevel level, double done, boolean burning) {
		double angle = Math.toRadians(facing + WHIP_HALF_ANGLE * (1 - 2 * done));
		for (double r = 3; r <= WHIP_REACH; r += 0.7) {
			KrampusEffects.dot(level, burning ? ParticleTypes.FLAME : ParticleTypes.CRIT, getX() - Math.sin(angle) * r,
					getY() + 1.1, getZ() + Math.cos(angle) * r);
		}
		KrampusEffects.dot(level, ParticleTypes.SWEEP_ATTACK, getX() - Math.sin(angle) * (WHIP_REACH - 2), getY() + 1.2,
				getZ() + Math.cos(angle) * (WHIP_REACH - 2));
	}

	/** Hits everyone in the arc once: damage, knockback, slowed by the chains. */
	private void sweep(ServerLevel level, List<ServerPlayer> foes, double reach, double halfAngle, double factor,
			boolean burning) {
		for (ServerPlayer player : foes) {
			if (!inReach(player, facing, reach, halfAngle) || !hasLineOfSight(player) || !struck.add(player.getUUID())) {
				continue;
			}
			if (strike(level, player, hit(factor))) {
				KrampusEffects.throwBack(player, position(), 1.25, 0.4);
				KrampusEffects.sound(level, player.position(), "minecraft:item.trident.hit", 1.5f, 0.6f);
				KrampusEffects.sound(level, player.position(), "minecraft:block.chain.break", 1.5f, 0.8f);
				player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 2), this);
				if (burning && !raging) { // Krampusnacht hits freeze instead
					player.igniteForSeconds(4);
				}
			}
		}
	}

	private void tickFireWhip(ServerLevel level, List<ServerPlayer> foes) {
		if (stateTicks < 12 || stateTicks > 18 && stateTicks < 24) {
			if (prey != null) {
				face(prey, TURN);
			}
		}
		if (stateTicks == 12 || stateTicks == 24) {
			struck.clear();
			KrampusEffects.sound(level, position(), "minecraft:entity.player.attack.sweep", 2f, 0.5f);
			KrampusEffects.sound(level, position(), "minecraft:item.firecharge.use", 2f, 0.7f);
			KrampusEffects.sound(level, position(), "minecraft:block.chain.break", 2f, 0.5f);
		}
		if (stateTicks >= 5 && stateTicks <= 32) {
			chainTrail(level, true);
		}
		if (stateTicks >= 12 && stateTicks <= 19) {
			sweepTrail(level, (stateTicks - 12) / 7.0, true);
		} else if (stateTicks >= 23 && stateTicks <= 30) {
			sweepTrail(level, 1 - (stateTicks - 23) / 7.0, true);
		}
		if (stateTicks >= 14 && stateTicks <= 18 || stateTicks >= 25 && stateTicks <= 29) {
			sweep(level, foes, WHIP_REACH, WHIP_HALF_ANGLE, 0.9, true);
		}
		if (stateTicks == 35) {
			KrampusEffects.sound(level, position(), "minecraft:entity.ghast.shoot", 2f, 0.6f);
		}
		if (stateTicks >= 35 && stateTicks <= 46) {
			fire(level, foes, 12);
		}
	}

	private void tickBreath(ServerLevel level, List<ServerPlayer> foes) {
		// The animation spins him once around; the fire follows his head.
		if (prey != null && stateTicks < 20) {
			face(prey, TURN);
		}
		if (stateTicks == 2) {
			KrampusEffects.sound(level, position(), "minecraft:entity.breeze.inhale", 2f, 0.5f);
		} else if (stateTicks < 21) {
			Vec3 mouth = bone("fx_fire1");
			level.sendParticles(ParticleTypes.SMALL_FLAME, mouth.x, mouth.y, mouth.z, 2, 0.4, 0.4, 0.4, 0.01);
		} else if (stateTicks <= 71) {
			if (stateTicks == 21) {
				KrampusEffects.sound(level, position(), "minecraft:entity.ghast.shoot", 2.5f, 0.5f);
				KrampusEffects.sound(level, position(), "minecraft:entity.ender_dragon.growl", 1.5f, 0.8f);
			}
			if (stateTicks % 8 == 4) {
				KrampusEffects.sound(level, position(), "minecraft:item.firecharge.use", 1.5f, 0.5f);
			}
			if (stateTicks % 6 == 2) {
				KrampusEffects.sound(level, position(), "minecraft:entity.blaze.shoot", 1.6f, 0.5f);
			}
			fire(level, foes, Math.min(FIRE_REACH, 6 + 2 * (stateTicks - 21)));
		}
	}

	/** One tick of fire from his mouth, the way his head points. */
	private void fire(ServerLevel level, List<ServerPlayer> foes, double reach) {
		Vec3 mouth = bone("fx_fire1");
		Vec3 aim = boneDirection("fx_fire1");
		float yaw = KrampusShapes.yawTo(aim.x, aim.z);
		Vec3 ahead = new Vec3(aim.x, 0, aim.z).normalize();
		for (int i = 0; i < 12; i++) {
			Vec3 spread = new Vec3(getRandom().nextGaussian(), getRandom().nextGaussian() * 0.6, getRandom().nextGaussian())
					.scale(0.07);
			// Down from his head to the ground at the end of the stream.
			Vec3 way = ahead.scale(reach).add(0, getY() + 0.5 - mouth.y, 0).scale(0.055);
			KrampusEffects.fly(level, i % 4 == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.FLAME, mouth,
					way.add(spread));
		}
		for (ServerPlayer player : foes) {
			int last = scorchedAt.getOrDefault(player.getUUID(), -100);
			if (tickCount - last >= 10 && inReach(player, yaw, reach, 28) && hasLineOfSight(player)) {
				scorchedAt.put(player.getUUID(), tickCount);
				KrampusEffects.sound(level, player.position(), "minecraft:entity.blaze.ambient", 1f, 1.4f);
				if (!raging) {
					player.igniteForSeconds(6);
				}
				strike(level, player, hit(0.6));
			}
		}
	}

	/** Whether nothing solid is between him and the air above a spot. */
	private boolean open(ServerLevel level, Vec3 spot) {
		return level.clip(new ClipContext(position().add(0, 1.5, 0), spot.add(0, 1.2, 0), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
	}

	private void tickBell(ServerLevel level) {
		double reach = raging ? 22 : 18;
		if (stateTicks >= 4 && stateTicks < FIRST_WAVE) {
			// The warning: the bell glows (in the model), rings, and gold marks how far the wave will go.
			if (stateTicks % 6 == 0) {
				KrampusEffects.sound(level, position(), "minecraft:block.note_block.bell", 3f, 0.5f + stateTicks * 0.02f);
			}
			if (stateTicks == 6) {
				KrampusEffects.sound(level, position(), "minecraft:block.bell.resonate", 3f, 0.8f);
			} else if (stateTicks == 14) {
				KrampusEffects.sound(level, position(), "minecraft:block.respawn_anchor.charge", 3f, 0.5f);
			}
			if (stateTicks % 4 == 0) {
				KrampusEffects.circle(level, KrampusEffects.GOLD, position(), reach, 1);
				Vec3 bell = bone("bell");
				level.sendParticles(ParticleTypes.END_ROD, bell.x, bell.y - 0.6, bell.z, 3, 0.3, 0.3, 0.3, 0.02);
			}
		} else if (stateTicks == FIRST_WAVE || stateTicks == 38) {
			KrampusEffects.sound(level, position(), "minecraft:block.bell.use", 4f, 0.5f);
			KrampusEffects.sound(level, position(), "minecraft:entity.warden.sonic_boom", 1.2f, 0.7f);
			KrampusEffects.sound(level, position(), "minecraft:block.anvil.land", 1.5f, 0.5f);
			KrampusEffects.sound(level, position(), "minecraft:item.mace.smash_ground_heavy", 2f, 0.7f);
			effects.ring(level, reach, hit(stateTicks == FIRST_WAVE ? 1.0 : 0.7));
		}
	}

	private void tickSack(ServerLevel level) {
		if (stateTicks < 18 && prey != null) {
			face(prey, TURN);
		}
		// Nothing can hurt him now: blue, with a shimmer around him.
		level.sendParticles(ParticleTypes.ENCHANT, getX(), getY() + 2, getZ(), 12, 1.2, 1.5, 1.2, 0.3);
		if (stateTicks == 8) {
			KrampusEffects.sound(level, position(), "minecraft:entity.evoker.prepare_summon", 2f, 0.7f);
		} else if (stateTicks == 22) {
			chooseLandings(level);
			KrampusEffects.sound(level, position(), "minecraft:entity.vex.charge", 2f, 0.6f);
			KrampusEffects.sound(level, position(), "minecraft:particle.soul_escape", 3f, 0.7f);
		}
		// Souls arc out of the sack and land one after another.
		for (int i = 0; i < landings.size() && stateTicks >= 22; i++) {
			float flight = (stateTicks - 23 - i * 2) / 16f;
			if (flight > 0 && flight <= 1) {
				Vec3 from = bone("sack").add(0, 1, 0);
				Vec3 to = landings.get(i);
				Vec3 at = from.lerp(to, flight).add(0, Math.sin(flight * Math.PI) * 2.2, 0);
				level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y, at.z, 4, 0.1, 0.1, 0.1, 0.01);
				level.sendParticles(ParticleTypes.SOUL, at.x, at.y, at.z, 1, 0.1, 0.1, 0.1, 0.01);
			}
		}
		if (stateTicks >= 39 && stateTicks % 2 == 1) {
			land(level, 1);
		}
	}

	private void chooseLandings(ServerLevel level) {
		int count = KrampusBrain.minions(phase, fewestMinions, minionScaling.minionCount(), getRandom()::nextInt);
		List<Vec3> chosen = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			// A fan in front of him, wider for more of them, every second one closer.
			double side = Math.min(150, 80 + 10 * Math.max(0, count - 6));
			double angle = Math.toRadians(facing + (count == 1 ? 0 : -side + 2 * side * i / (count - 1)));
			double reach = i % 2 == 0 ? 5.6 : 4;
			Vec3 spot = position().add(-Math.sin(angle) * reach, 0, Math.cos(angle) * reach);
			Vec3 ground = open(level, spot) ? KrampusEffects.ground(level, spot, this) : null;
			boolean fits = ground != null && level.noCollision(
					new AABB(ground.x - 0.5, ground.y + 0.05, ground.z - 0.5, ground.x + 0.5, ground.y + 2.8, ground.z + 0.5));
			chosen.add(fits ? ground : position());
		}
		landings = List.copyOf(chosen);
		landed = 0;
		squad = MinionKind.squad(count, minions.stream().map(m -> m.kind).toList(), getRandom()::nextInt);
	}

	/** Summons at the next {@code count} landing places. */
	private void land(ServerLevel level, int count) {
		boolean strong = KrampusBrain.strongMinions(phase);
		for (int i = 0; i < count && landed < landings.size(); i++) {
			Vec3 at = landings.get(landed);
			MinionKind kind = squad.get(landed);
			landed++;
			KrampusMinions.summon(level, this, kind, strong,
					new Point(RunController.dimensionOf(level), at.x, at.y, at.z, facing, 0f), runId, minionScaling)
					.ifPresent(minions::add);
			level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.6, at.z, 20, 0.3, 0.5, 0.3, 0.05);
			KrampusEffects.sound(level, at, "minecraft:entity.evoker.cast_spell", 1.5f, 0.8f);
			KrampusEffects.sound(level, at, "minecraft:block.note_block.chime", 1.5f, 0.6f);
		}
	}

	// ---- charge ----

	/** Free way in front of him, at most as far as he charges. */
	private double laneLength(ServerLevel level) {
		Vec3 from = position().add(0, 1.6, 0);
		HitResult wall = level.clip(new ClipContext(from, from.add(ahead(KrampusCharge.MAX_DISTANCE)),
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		return wall.getLocation().distanceTo(from);
	}

	/** Whether his horns touch a wall; steps he can climb don't count. */
	private boolean wallAhead(ServerLevel level, Vec3 way, double further) {
		AABB chest = new AABB(getX() - 0.5, getY() + 1.35, getZ() - 0.5, getX() + 0.5, getY() + 3.2, getZ() + 0.5)
				.expandTowards(way.scale(HORNS - 0.5 + further));
		return level.getBlockCollisions(this, chest).iterator().hasNext();
	}

	/** Aims at his target, then locks: the line turns gold and from there on there is time to step aside. */
	private void tickChargeStart(ServerLevel level) {
		boolean locked = stateTicks >= CHARGE_LOCK;
		if (chargingHome) {
			faceHome(TURN);
		} else if (prey != null && !locked) {
			face(prey, TURN);
		}
		if (stateTicks == CHARGE_LOCK) {
			KrampusEffects.sound(level, position(), "minecraft:entity.goat.ram_impact", 2.5f, 0.5f);
			KrampusEffects.sound(level, position(), "minecraft:block.note_block.bell", 2.5f, 1.2f);
		} else if (stateTicks == 10) {
			KrampusEffects.sound(level, position(), "minecraft:entity.horse.angry", 2f, 0.5f);
		}
		if (stateTicks == 4) {
			KrampusEffects.sound(level, position(), "minecraft:entity.goat.screaming.prepare_ram", 3f, 0.5f);
		}
		if (stateTicks >= 4 && stateTicks % 2 == 0) {
			// The lane he will run along, as wide as he is, up to the wall.
			double lane = chargingHome ? Math.min(flatHome(), KrampusCharge.MAX_DISTANCE) : laneLength(level);
			Vec3 side = new Vec3(-ahead(1).z, 0, ahead(1).x).scale(1.3);
			for (double i = 1.5; i < lane; i += 0.8) {
				Vec3 at = position().add(ahead(i)).add(0, 0.2, 0);
				for (Vec3 on : List.of(at, at.add(side), at.subtract(side))) {
					KrampusEffects.dot(level, locked ? KrampusEffects.GOLD : KrampusEffects.RED, on.x, on.y, on.z);
				}
			}
		}
		if (stateTicks >= 3) {
			// Snorting, and dust flying up behind him.
			Vec3 nose = bone("jaw").add(ahead(0.7));
			level.sendParticles(ParticleTypes.LARGE_SMOKE, nose.x, nose.y, nose.z, 3, 0.15, 0.1, 0.15, 0.03);
			level.sendParticles(ParticleTypes.FLAME, nose.x, nose.y, nose.z, 2, 0.1, 0.1, 0.1, 0.02);
			Vec3 behind = position().add(ahead(-0.8));
			level.sendParticles(ParticleTypes.CLOUD, behind.x, behind.y + 0.2, behind.z, 4, 0.5, 0.1, 0.5, 0.06);
		}
		if (stateTicks % 4 == 0) {
			// Pawing the ground, faster and higher until he runs.
			KrampusEffects.sound(level, position(), "minecraft:entity.ravager.step", 2.5f, 0.6f);
			KrampusEffects.sound(level, position(), "minecraft:block.note_block.bass", 2.5f, 0.5f + stateTicks * 0.04f);
		}
		if (stateTicks >= rig().lengthTicks("charge_start")) {
			chargeFrom = position();
			lastCharge = position();
			charge = new KrampusCharge(raging ? 1.3 : 1.1, chargingHome ? flatHome()
					: Math.max(20, (prey == null ? 0 : flatDistance(prey)) + 9));
			blockedTicks = 0;
			KrampusEffects.sound(level, position(), "minecraft:entity.ravager.roar", 2.5f, 0.9f);
			KrampusEffects.sound(level, position(), "minecraft:item.mace.smash_air", 2f, 0.6f);
			enter(State.CHARGING, "charge_loop");
		}
	}

	private void tickCharging(ServerLevel level, List<ServerPlayer> foes) {
		getNavigation().stop();
		double speed = charge.tick(position().subtract(chargeFrom).horizontalDistance());
		// Bends a little towards a target still far ahead; close up he can only run straight.
		if (chargingHome) {
			if (flatHome() > 2) {
				faceHome(2);
			}
		} else if (prey != null && !charge.hasHit() && speed > 0
				&& prey.position().subtract(position()).dot(ahead(1)) > CHARGE_STRAIGHT) {
			face(prey, raging ? 1.2f : 0.8f);
		}
		Vec3 way = ahead(1);
		double moved = position().subtract(lastCharge).dot(way);
		lastCharge = position();
		boolean smashed = smashAhead(level, way);
		if (stateTicks > 2) {
			blockedTicks = !smashed && speed > 0 && moved < speed * 0.3 ? blockedTicks + 1 : 0;
		}
		boolean blocked = blockedTicks >= 3 || wallAhead(level, way, 0.02);
		if (blocked && speed > 0) {
			hitWall(level);
			return;
		}
		if (speed <= 0 || stateTicks > 70 || !floorAhead(level, way)) {
			hold();
			boolean missed = !charge.hasHit() && !chargingHome;
			chargingHome = false;
			hunt();
			if (raging && missed && !chargedAgain && prey != null) {
				chargedAgain = true;
				begin(KrampusAttack.CHARGE);
			} else {
				chargedAgain = false;
			}
			return;
		}
		// The last step before a wall is only as long as it takes to reach it with the horns.
		double step = speed;
		while (step > 0.1 && wallAhead(level, way, step)) {
			step -= 0.1;
		}
		setDeltaMovement(way.x * step, getDeltaMovement().y, way.z * step);
		if (stateTicks % 3 == 0) {
			KrampusEffects.sound(level, position(), "minecraft:entity.ravager.step", 2f, 0.7f);
			KrampusEffects.sound(level, position(), "minecraft:entity.horse.gallop", 2f, 0.5f);
			level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 6, 0.5, 0.1, 0.5, 0.05);
		}
		if (raging && stateTicks % 3 == 0) {
			effects.burnGround(level, position(), 80);
		}
		AABB horns = getBoundingBox().inflate(0.8, 0.3, 0.8);
		for (ServerPlayer player : foes) {
			if (horns.intersects(player.getBoundingBox()) && struck.add(player.getUUID())) {
				ram(level, player, way);
				KrampusEffects.sound(level, position(), "minecraft:entity.goat.ram_impact", 2f, 0.6f);
				KrampusEffects.sound(level, position(), "minecraft:item.mace.smash_ground", 2f, 0.8f);
				KrampusEffects.sound(level, position(), "minecraft:entity.breeze.slide", 1.5f, 0.5f);
			}
		}
	}

	/** Runs a player over: true damage and a launch up and away along his way, both by his speed. Slows him down. */
	private void ram(ServerLevel level, ServerPlayer player, Vec3 way) {
		double force = charge.force();
		DamageSource source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
				.getOrThrow(CHARGE_DAMAGE), this);
		if (player.hurtServer(level, source, charge.damage()) && raging) {
			freeze(player);
		}
		KrampusEffects.throwBack(player, player.position().subtract(way), 0.6 + 1.4 * force, 0.35 + 0.65 * force);
		charge.hitSomebody();
	}

	/** Smashes every smashable block his body is about to enter. */
	private boolean smashAhead(ServerLevel level, Vec3 way) {
		AABB body = getBoundingBox().inflate(0.25, 0, 0.25).expandTowards(way.scale(HORNS + 0.8));
		boolean any = false;
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(body.minX, body.minY + 0.05, body.minZ),
				BlockPos.containing(body.maxX, body.maxY, body.maxZ))) {
			any |= SmashedBlocks.smash(level, pos, runId);
		}
		if (any) {
			KrampusEffects.sound(level, position(), "minecraft:entity.zombie.break_wooden_door", 1.5f, 0.7f);
		}
		return any;
	}

	private boolean floorAhead(ServerLevel level, Vec3 way) {
		Vec3 next = position().add(way.scale(1.8)).add(0, 1.3, 0);
		return level.clip(new ClipContext(next, next.add(0, -5.3, 0), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS;
	}

	private void hitWall(ServerLevel level) {
		hold();
		chargedAgain = false;
		chargingHome = false;
		KrampusEffects.sound(level, position(), "minecraft:entity.generic.explode", 1.5f, 0.8f);
		KrampusEffects.sound(level, position(), "minecraft:entity.ravager.stunned", 2f, 0.7f);
		KrampusEffects.sound(level, position(), "minecraft:entity.wither.break_block", 1.5f, 0.7f);
		Vec3 front = position().add(ahead(1)).add(0, 2.5, 0);
		level.sendParticles(ParticleTypes.EXPLOSION, front.x, front.y, front.z, 2, 0.4, 0.4, 0.4, 0);
		enter(State.STUNNED, "charge_stunned");
	}

	// ---- damage ----

	private boolean untouchable() {
		return state == State.SPAWN || state == State.RAGE || state == State.DYING
				|| state == State.RECHARGE || sacking() || guarded();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.hurtServer(level, source, amount);
		}
		// Arrows, tridents and the like bounce off.
		boolean projectile = source.is(DamageTypeTags.IS_PROJECTILE);
		boolean harmless = projectile || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_FIRE)
				|| source.is(DamageTypeTags.IS_DROWNING) || source.is(DamageTypes.IN_WALL)
				|| source.is(DamageTypes.CRAMMING)
				|| source.getEntity() instanceof Mob mob && mob.entityTags().contains(KrampusMinions.TAG);
		if (untouchable() || harmless) {
			if ((projectile || sacking() || guarded()) && source.getEntity() instanceof ServerPlayer) {
				KrampusEffects.sound(level, position(), "minecraft:item.shield.block", 1f, 0.8f);
			}
			return false;
		}
		float scaled = (float) (amount * damageTaken * (state == State.STUNNED ? STUNNED_DAMAGE : 1));
		if (source.getEntity() instanceof ServerPlayer attacker) {
			// Everybody's hits count: the pause between two hits is each attacker's own.
			scaled = hitWindows.admit(attacker.getUUID(), scaled, tickCount);
			if (scaled <= 0) {
				return false;
			}
			damageCooldownTime = 0;
		}
		boolean hurt = super.hurtServer(level, source, scaled);
		if (hurt && model != null && state != State.DYING) {
			showHit(level, source, amount);
			if (state == State.HUNT && hurtPause == 0) {
				hurtPause = 50;
				animator.start("hurt");
			}
		}
		return hurt;
	}

	/** Feedback for one hit: a flash, a jolt away from the attacker, splinters where it landed, and a thud. */
	private void showHit(ServerLevel level, DamageSource source, float amount) {
		if (hurtTicks > 0) {
			flashAgain = true;
		} else {
			hurtTicks = FLASH_TICKS;
		}
		Vec3 from = source.getSourcePosition();
		if (from == null) {
			return;
		}
		Vec3 away = position().subtract(from).multiply(1, 0, 1).normalize();
		Vec3 pushed = jolt.add(away.scale(Math.min(MOST_JOLT, 0.06 + JOLT * amount)));
		jolt = pushed.length() > MOST_JOLT ? pushed.normalize().scale(MOST_JOLT) : pushed;
		Vec3 at = position().add(0, 2, 0).subtract(away.scale(0.8));
		if (source.getEntity() instanceof ServerPlayer attacker) {
			Vec3 eye = attacker.getEyePosition();
			at = getBoundingBox().inflate(0.4, 0, 0.4).clip(eye, eye.add(attacker.getLookAngle().scale(8))).orElse(at);
			// Vanilla's hearts: it looks for them on the hitbox, whose health never changes.
			level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, at.x, at.y, at.z, (int) Math.min(10, amount / 2), 0.1, 0, 0.1, 0.2);
		}
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
				at.x, at.y, at.z, (int) Math.min(24, 5 + amount), 0.15, 0.15, 0.15, 0.1);
		KrampusEffects.sound(level, at, "minecraft:entity.player.attack.strong", 1f, 0.75f + getRandom().nextFloat() * 0.2f);
	}

	@Override
	protected void actuallyHurt(ServerLevel level, DamageSource source, float amount) {
		super.actuallyHurt(level, source, amount);
		float floor = getMaxHealth() * RAGE_FLOOR;
		if (!raging && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && getHealth() < floor) {
			setHealth(floor);
		}
	}

	/** A killing blow starts the death animation; the Boss only counts as dead when it ends. */
	@Override
	public void die(DamageSource source) {
		if (reallyDying || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || model == null
				|| !(level() instanceof ServerLevel level)) {
			super.die(source);
			return;
		}
		setHealth(1);
		hold();
		enter(State.DYING, "death");
		effects.clearHazards();
		props.clear();
		banishMinions(level);
		hurtTicks = 0;
		flashAgain = false;
		bar.setProgress(0f);
		KrampusEffects.sound(level, position(), "minecraft:entity.ravager.death", 3f, 0.5f);
		KrampusEffects.sound(level, position(), "minecraft:block.bell.resonate", 3f, 0.5f);
		DungeonsServer dungeons = DungeonsServer.current();
		if (dungeons != null) {
			dungeons.runs().bossFalling(runId, level.getServer().getTickCount());
		}
	}

	private void tickDying(ServerLevel level) {
		hold();
		if (stateTicks == 22) {
			KrampusEffects.sound(level, position(), "minecraft:entity.ravager.hurt", 2f, 0.4f);
		} else if (stateTicks == 68) {
			KrampusEffects.sound(level, position(), "minecraft:particle.soul_escape", 4f, 0.5f);
		}
		if (stateTicks == 55) {
			KrampusEffects.sound(level, position(), "minecraft:block.bell.use", 3f, 0.4f);
			KrampusEffects.sound(level, position(), "minecraft:item.mace.smash_ground_heavy", 2f, 0.6f);
			slam(level, List.of(), 0, 0);
		} else if (stateTicks > 60 && stateTicks % 3 == 0) {
			level.sendParticles(ParticleTypes.SOUL, getX(), getY() + 1, getZ(), 6, 1.2, 0.5, 1.2, 0.03);
		}
		if (stateTicks >= DEATH_TICKS) {
			reallyDying = true;
			setHealth(0);
			die(damageSources().generic());
		}
	}

	@Override
	protected void tickDeath() {
		if (level() instanceof ServerLevel level && !isRemoved()) {
			puff(level);
			remove(RemovalReason.KILLED);
		}
	}

	private void puff(ServerLevel level) {
		level.sendParticles(ParticleTypes.POOF, getX(), getY() + 1.5, getZ(), 60, 1, 1.2, 1, 0.1);
		level.sendParticles(ParticleTypes.SOUL, getX(), getY() + 1.5, getZ(), 30, 1, 1.2, 1, 0.1);
	}

	/** His Run is over without his death. */
	public void vanish(ServerLevel level) {
		puff(level);
		banishMinions(level);
		discard();
	}

	private void banishMinions(ServerLevel level) {
		for (KrampusMinion minion : minions) {
			level.sendParticles(ParticleTypes.POOF, minion.getX(), minion.getY() + 0.6, minion.getZ(), 15, 0.3, 0.5, 0.3, 0.05);
			minion.discard();
		}
		minions.clear();
	}

	@Override
	public void remove(RemovalReason reason) {
		super.remove(reason);
		bar.removeAllPlayers();
		if (model != null) {
			model.discard();
			hitbox.discard();
		}
		if (level() instanceof ServerLevel level) {
			effects.clear(level);
			props.clear();
		}
	}

	// ---- what doesn't apply to him ----

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	/** Not even visibly: neither his own fire nor fire swords set him alight. */
	@Override
	public void igniteForTicks(int ticks) {
	}

	@Override
	public boolean canBeAffected(MobEffectInstance effect) {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	public boolean startRiding(Entity vehicle, boolean force, boolean sendEvent) {
		return false;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return untouchable() ? null : SoundEvents.RAVAGER_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.RAVAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.RAVAGER_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState block) {
		playSound(SoundEvents.RAVAGER_STEP, 1.2f, 0.6f);
	}
}
