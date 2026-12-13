package se.metacraft.winter_dungeons.mc.boss;

import se.metacraft.winter_dungeons.core.boss.KrampusShapes;
import se.metacraft.winter_dungeons.core.boss.KrampusWave;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the fight leaves around Krampus: burning ground, shockwaves, stunned players and the Krampusnacht
 * snowstorm. Everything here ends with {@link #clear}.
 */
public final class KrampusEffects {
	static final DustParticleOptions GOLD = new DustParticleOptions(0xF5C542, 1.6f);
	public static final DustParticleOptions RED = new DustParticleOptions(0xE3262E, 1.4f);

	private static final Identifier STUN = Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "bell_stun");
	private static final int STUN_TICKS = 30;
	/** After a stun wears off, how long the player can't be stunned again. */
	private static final int STUN_PAUSE_TICKS = 40;
	private static final double PATCH_RADIUS = 1.5;
	private static final int MAX_PATCHES = 140;

	private record Patch(Vec3 at, int until) {
	}

	private static final class Ring {
		private final Vec3 centre;
		private final KrampusWave wave;
		private final float damage;
		private final Set<UUID> hit = new HashSet<>();
		/** Players it is passing right now without having hit them. */
		private final Set<UUID> over = new HashSet<>();

		private Ring(Vec3 centre, double reach, float damage) {
			this.centre = centre;
			this.wave = new KrampusWave(reach);
			this.damage = damage;
		}
	}

	private final KrampusBoss boss;
	private final List<Patch> patches = new ArrayList<>();
	private final List<Ring> rings = new ArrayList<>();
	/** Stunned players and when it ends. */
	private final Map<UUID, Integer> stunned = new HashMap<>();
	private final Map<UUID, Integer> burnedAt = new HashMap<>();
	private final Set<UUID> inStorm = new HashSet<>();
	private boolean storm;

	KrampusEffects(KrampusBoss boss) {
		this.boss = boss;
	}

	public static void sound(ServerLevel level, Vec3 at, String id, float volume, float pitch) {
		Holder<SoundEvent> event = BuiltInRegistries.SOUND_EVENT.get(Identifier.parse(id)).orElse(null);
		if (event == null) {
			DungeonsMod.LOGGER.warn("Krampus sound {} doesn't exist", id);
			return;
		}
		level.playSound(null, at.x, at.y, at.z, event, SoundSource.HOSTILE, volume, pitch);
	}

	/** Throws a player {@code away} (horizontal strength) and up from a point, and tells their client. */
	public static void throwBack(ServerPlayer player, Vec3 from, double away, double up) {
		Vec3 flat = new Vec3(player.getX() - from.x, 0, player.getZ() - from.z);
		Vec3 push = flat.lengthSqr() < 1e-4 ? Vec3.ZERO : flat.normalize().scale(away);
		player.setDeltaMovement(push.x, up, push.z);
		player.connection.send(new ClientboundSetEntityMotionPacket(player));
	}

	/**
	 * Hurts the player without moving them: the push vanilla gives every hit is taken back (user, 2026-12-12: only the
	 * arbalists' charged shot pushes).
	 */
	public static boolean hurtInPlace(ServerPlayer player, ServerLevel level, DamageSource source, float damage) {
		Vec3 before = player.getDeltaMovement();
		boolean hurt = player.hurtServer(level, source, damage);
		if (hurt) {
			player.setDeltaMovement(before);
			player.connection.send(new ClientboundSetEntityMotionPacket(player));
		}
		return hurt;
	}

	/** One particle exactly there. */
	public static void dot(ServerLevel level, ParticleOptions particle, double x, double y, double z) {
		level.sendParticles(particle, x, y, z, 1, 0, 0, 0, 0);
	}

	/** A particle flying along {@code velocity} (a count of 0 means: use the offsets as its direction). */
	static void fly(ServerLevel level, ParticleOptions particle, Vec3 at, Vec3 velocity) {
		level.sendParticles(particle, at.x, at.y, at.z, 0, velocity.x, velocity.y, velocity.z, 1);
	}

	public static void circle(ServerLevel level, ParticleOptions particle, Vec3 centre, double radius, double perBlock) {
		int points = Math.max(8, (int) (radius * 2 * Math.PI * perBlock));
		for (int i = 0; i < points; i++) {
			double angle = i * 2 * Math.PI / points;
			dot(level, particle, centre.x + Math.cos(angle) * radius, centre.y + 0.15, centre.z + Math.sin(angle) * radius);
		}
	}

	/** The ground under a point (up to 1 above and 4 below it), or {@code null}. */
	public static Vec3 ground(ServerLevel level, Vec3 at, Entity boss) {
		BlockHitResult hit = level.clip(new ClipContext(at.add(0, 1, 0), at.add(0, -4, 0), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, boss));
		return hit.getType() == HitResult.Type.MISS || hit.isInside() ? null : hit.getLocation();
	}

	/** Sets the ground under a point on fire for a while (particles and damage only; no block changes). */
	void burnGround(ServerLevel level, Vec3 at, int ticks) {
		Vec3 ground = ground(level, at, boss);
		if (ground == null) {
			return;
		}
		if (patches.size() >= MAX_PATCHES) {
			patches.removeFirst();
		}
		patches.add(new Patch(ground, boss.tickCount + ticks));
	}

	/** Starts a shockwave that hurts and stuns whoever it passes. */
	void ring(ServerLevel level, double reach, float damage) {
		rings.add(new Ring(boss.position(), reach, damage));
	}

	void startStorm() {
		storm = true;
	}

	void tick(ServerLevel level, List<ServerPlayer> foes, List<ServerPlayer> watchers) {
		tickPatches(level, foes);
		tickRings(level, foes);
		tickStuns(level);
		if (storm) {
			tickStorm(level, watchers);
		}
	}

	private void tickPatches(ServerLevel level, List<ServerPlayer> foes) {
		int now = boss.tickCount;
		patches.removeIf(p -> p.until() <= now);
		if (now % 4 == 0) {
			for (Patch patch : patches) {
				level.sendParticles(ParticleTypes.FLAME, patch.at().x, patch.at().y + 0.1, patch.at().z, 3,
						PATCH_RADIUS / 2, 0.05, PATCH_RADIUS / 2, 0.01);
				if (now % 12 == 0) {
					level.sendParticles(ParticleTypes.LARGE_SMOKE, patch.at().x, patch.at().y + 0.3, patch.at().z, 1,
							0.4, 0.1, 0.4, 0);
				}
			}
			if (now % 40 == 0 && !patches.isEmpty()) {
				sound(level, patches.getLast().at(), "minecraft:block.fire.ambient", 1f, 1f);
			}
		}
		for (ServerPlayer player : foes) {
			if (now - burnedAt.getOrDefault(player.getUUID(), -100) < 10) {
				continue;
			}
			for (Patch patch : patches) {
				double dy = player.getY() - patch.at().y;
				if (dy > -0.8 && dy < 1.2
						&& Math.hypot(player.getX() - patch.at().x, player.getZ() - patch.at().z) < PATCH_RADIUS) {
					burnedAt.put(player.getUUID(), now);
					player.igniteForSeconds(3);
					player.hurtServer(level, boss.damageSources().inFire(), boss.hit(0.2));
					break;
				}
			}
		}
	}

	private void tickRings(ServerLevel level, List<ServerPlayer> foes) {
		for (Iterator<Ring> all = rings.iterator(); all.hasNext(); ) {
			Ring ring = all.next();
			ring.wave.tick();
			double front = ring.wave.front();
			double back = ring.wave.back();
			// Both edges of the band that has to be jumped, and dust between them.
			circle(level, GOLD, ring.centre, front, 1.5);
			circle(level, ParticleTypes.CLOUD, ring.centre, (front + back) / 2, 0.4);
			if (back > 0) {
				circle(level, RED, ring.centre, back, 0.8);
			}
			for (ServerPlayer player : foes) {
				double distance = Math.hypot(player.getX() - ring.centre.x, player.getZ() - ring.centre.z);
				UUID id = player.getUUID();
				boolean touched = Math.abs(player.getY() - ring.centre.y) < 6
						&& ring.wave.touches(distance, player.getBbWidth() / 2);
				if (!touched) {
					if (ring.over.remove(id)) {
						sound(level, player.position(), "minecraft:block.note_block.chime", 0.8f, 1.6f);
					}
				} else if (!ring.hit.contains(id)) {
					if (jumpsOver(level, player)) {
						ring.over.add(id);
						continue;
					}
					ring.hit.add(id);
					ring.over.remove(id);
					sound(level, player.position(), "minecraft:block.bell.use", 1.5f, 0.7f);
					boss.strike(level, player, ring.damage);
					throwBack(player, ring.centre, 0.4, 0.25);
					stun(player);
				}
			}
			if (ring.wave.over()) {
				all.remove();
			}
		}
	}

	private boolean jumpsOver(ServerLevel level, ServerPlayer player) {
		Vec3 ground = ground(level, player.position(), boss);
		return KrampusShapes.jumpsOver(player.onGround(), ground == null ? 4 : player.getY() - ground.y);
	}

	private void stun(ServerPlayer player) {
		int now = boss.tickCount;
		if (now < stunned.getOrDefault(player.getUUID(), -STUN_PAUSE_TICKS) + STUN_PAUSE_TICKS) {
			return;
		}
		stunned.put(player.getUUID(), now + STUN_TICKS);
		player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, STUN_TICKS, 6, false, false), boss);
		player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, STUN_TICKS, 1, false, false), boss);
		AttributeInstance jump = player.getAttribute(Attributes.JUMP_STRENGTH);
		if (jump != null) {
			// Transient: never saved with the player.
			jump.addOrUpdateTransientModifier(new AttributeModifier(STUN, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	private void tickStuns(ServerLevel level) {
		int now = boss.tickCount;
		for (Iterator<Map.Entry<UUID, Integer>> all = stunned.entrySet().iterator(); all.hasNext(); ) {
			Map.Entry<UUID, Integer> entry = all.next();
			ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
			if (now == entry.getValue()) {
				unstun(player);
			} else if (now < entry.getValue() && player != null && now % 3 == 0) {
				level.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 2.1, player.getZ(), 3, 0.3, 0.1, 0.3, 0.02);
			}
			if (now > entry.getValue() + STUN_PAUSE_TICKS) {
				all.remove();
			}
		}
	}

	private static void unstun(ServerPlayer player) {
		AttributeInstance jump = player == null ? null : player.getAttribute(Attributes.JUMP_STRENGTH);
		if (jump != null) {
			jump.removeModifier(STUN);
		}
	}

	/** Snow and wind around each watcher, for their client only; where it can snow, also real snowfall and dark sky. */
	private void tickStorm(ServerLevel level, List<ServerPlayer> watchers) {
		int now = boss.tickCount;
		Set<UUID> present = new HashSet<>();
		for (ServerPlayer player : watchers) {
			present.add(player.getUUID());
			if (snows(level, player) && inStorm.add(player.getUUID())) {
				weather(player, true, 1f, 1f);
			}
			if (now % 2 == 0) {
				level.sendParticles(player, ParticleTypes.SNOWFLAKE, false, false, player.getX(), player.getY() + 3,
						player.getZ(), 40, 8, 3, 8, 0.15);
				level.sendParticles(player, ParticleTypes.WHITE_ASH, false, false, player.getX(), player.getY() + 2,
						player.getZ(), 30, 8, 3, 8, 0.1);
			}
		}
		for (Iterator<UUID> all = inStorm.iterator(); all.hasNext(); ) {
			UUID id = all.next();
			if (!present.contains(id)) {
				all.remove();
				realWeather(level.getServer().getPlayerList().getPlayer(id));
			}
		}
		if (now % 45 == 0) {
			sound(level, boss.position(), "minecraft:entity.breeze.whirl", 1.6f, 0.6f);
		}
		if (now % 110 == 0) {
			sound(level, boss.position(), "minecraft:entity.wither.ambient", 1.5f, 0.5f);
		}
	}

	/** Whether precipitation is snow there (elsewhere the client would show rain). */
	private static boolean snows(ServerLevel level, ServerPlayer player) {
		BlockPos at = player.blockPosition();
		return level.getBiome(at).value().getPrecipitationAt(at, level.getSeaLevel()) == Biome.Precipitation.SNOW;
	}

	private static void realWeather(ServerPlayer player) {
		if (player != null) {
			ServerLevel level = player.level();
			weather(player, level.isRaining(), level.getRainLevel(1f), level.getThunderLevel(1f));
		}
	}

	private static void weather(ServerPlayer player, boolean raining, float rain, float thunder) {
		player.connection.send(new ClientboundGameEventPacket(
				raining ? ClientboundGameEventPacket.START_RAINING : ClientboundGameEventPacket.STOP_RAINING, 0f));
		player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, rain));
		player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, thunder));
	}

	/** Hazards go out at once (he is falling); the storm stays until {@link #clear}. */
	void clearHazards() {
		patches.clear();
		rings.clear();
	}

	/** Everything back to normal for every player. */
	void clear(ServerLevel level) {
		clearHazards();
		for (UUID id : stunned.keySet()) {
			unstun(level.getServer().getPlayerList().getPlayer(id));
		}
		stunned.clear();
		for (UUID id : inStorm) {
			realWeather(level.getServer().getPlayerList().getPlayer(id));
		}
		inStorm.clear();
		storm = false;
	}
}
