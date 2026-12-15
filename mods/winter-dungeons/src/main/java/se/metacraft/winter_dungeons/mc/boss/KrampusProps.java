package se.metacraft.winter_dungeons.mc.boss;

import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.world.item.Items;
import se.metacraft.winter_dungeons.core.boss.KrampusShapes;
import se.metacraft.winter_dungeons.core.bridge.BridgeConfig;
import se.metacraft.winter_dungeons.core.bridge.BridgeThrow;
import se.metacraft.winter_dungeons.mc.mixin.DisplayAccessor;
import se.metacraft.winter_dungeons.mc.mob.DungeonMobs;
import se.metacraft.winter_dungeons.mc.model.ModelHolder;
import de.tomalbrc.bil.api.AnimatedEntity;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * What the minions throw, freeze and call up: snowballs, present bombs, ice patches and ghost reindeer. Moved and
 * checked here rather than by vanilla projectiles; shown by a {@link ModelHolder}. Gone when the fight ends. The Bridge
 * has its own for its snowmen's snowballs.
 */
public final class KrampusProps {
	/** An invisible display the model rides on. */
	private static class Carrier extends Display.ItemDisplay implements AnimatedEntity {
		private ModelHolder<Carrier> model;

		private Carrier(ServerLevel level) {
			super(DungeonMobs.PROP, level);
		}

		@Override
		public ModelHolder<Carrier> getHolder() {
			return model;
		}

		@Override
		public EntityType<?> getPolymerEntityType(PacketContext context) {
			return EntityTypes.ITEM_DISPLAY;
		}

		/** Its own data is an item display's already. */
		@Override
		public void modifyRawTrackedData(List<SynchedEntityData.DataValue<?>> data, ServerPlayer player, boolean initial) {
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	private abstract static class Prop {
		final Carrier carrier;
		float yaw;
		int age;

		Prop(ServerLevel level, String model, String animation, Vec3 at, float yaw, float size) {
			this.yaw = yaw;
			carrier = new Carrier(level);
			((DisplayAccessor) carrier).dungeons$setPosRotInterpolationDuration(2);
			carrier.snapTo(at.x, at.y, at.z, 0f, 0f);
			level.addFreshEntity(carrier);
			carrier.model = ModelHolder.show(carrier, model, animation, yaw, size, 1, null);
		}

		/** One tick; false when it is over. */
		abstract boolean tick(ServerLevel level, List<ServerPlayer> foes);

		Vec3 at() {
			return carrier.position();
		}

		void moveTo(Vec3 to) {
			carrier.setPos(to.x, to.y, to.z);
		}

		void play(String animation) {
			carrier.model.start(animation);
		}

		boolean played() {
			return carrier.model.finished();
		}

		void animate() {
			carrier.model.face(yaw);
			carrier.model.tick(1);
		}

		void discard() {
			carrier.discard();
		}
	}

	private static final double SNOWBALL_GRAVITY = 0.03;
	/** Blocks per tick. */
	private static final double SNOWBALL_SPEED = 0.65;
	private static final double BOMB_GRAVITY = 0.05;

	private final List<Prop> props = new ArrayList<>();

	public void tick(ServerLevel level, List<ServerPlayer> foes) {
		for (Prop prop : List.copyOf(props)) {
			prop.age++;
			if (prop.tick(level, foes)) {
				prop.animate();
			} else {
				prop.discard();
				props.remove(prop);
			}
		}
	}

	public void clear() {
		props.forEach(Prop::discard);
		props.clear();
	}

	private static Vec3 lob(Vec3 from, Vec3 to, double speed, double gravity) {
		int ticks = (int) Math.max(6, Math.min(30, from.distanceTo(to) / speed));
		double[] v = KrampusShapes.lob(to.x - from.x, to.y - from.y, to.z - from.z, gravity, ticks);
		return new Vec3(v[0], v[1], v[2]);
	}

	private static BlockHitResult wall(ServerLevel level, Vec3 from, Vec3 to, Entity context) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, context));
	}

	// ---- snowball ----

	/** What a snowball does, besides its damage, to a player it hurt. */
	@FunctionalInterface
	public interface Hit {
		void on(ServerPlayer player, Vec3 velocity);
	}

	private static class Snowball extends Prop {
		final LivingEntity thrower;
		private final double gravity;
		private final int lasts;
		private final float damage;
		private final Hit hit;
		Vec3 velocity;
		private boolean burst;

		/** @param lasts ticks until it bursts in the air */
		Snowball(ServerLevel level, LivingEntity thrower, Vec3 from, Vec3 velocity, double gravity, int lasts,
				float damage, float size, Hit hit) {
			super(level, "snowball_projectile", "fly", from, KrampusShapes.yawTo(velocity.x, velocity.z), size);
			this.thrower = thrower;
			this.velocity = velocity;
			this.gravity = gravity;
			this.lasts = lasts;
			this.damage = damage;
			this.hit = hit;
		}

		/** Who it hits on its way this tick. */
		Optional<ServerPlayer> struck(List<ServerPlayer> foes, Vec3 next, BlockHitResult wall) {
			return foes.stream().filter(player -> {
				AABB body = player.getBoundingBox().inflate(0.2);
				return body.contains(at()) || body.clip(at(), next).isPresent();
			}).findFirst();
		}

		DamageSource damageTo(ServerPlayer player) {
			return thrower.damageSources().mobProjectile(carrier, thrower);
		}

		@Override
		boolean tick(ServerLevel level, List<ServerPlayer> foes) {
			if (burst) {
				return !played();
			}
			Vec3 next = at().add(velocity);
			BlockHitResult wall = wall(level, at(), next, carrier);
			Optional<ServerPlayer> struck = struck(foes, next, wall);
			if (struck.isPresent()) {
				if (struck.get().hurtServer(level, damageTo(struck.get()), damage)) {
					hit.on(struck.get(), velocity);
				}
				burst(level, next);
				return true;
			}
			if (wall.getType() != HitResult.Type.MISS || age > lasts) {
				burst(level, wall.getType() == HitResult.Type.MISS ? next : wall.getLocation());
				return true;
			}
			level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, Items.SNOWBALL), at().x, at().y, at().z, 2, 0.15, 0.15, 0.15, 0);
			moveTo(next);
			velocity = velocity.add(0, -gravity, 0);
			return true;
		}

		private void burst(ServerLevel level, Vec3 where) {
			burst = true;
			moveTo(where);
			play("splat");
			level.sendParticles(ParticleTypes.SNOWFLAKE, where.x, where.y, where.z, 20, 0.4, 0.4, 0.4, 0.08);
			KrampusEffects.sound(level, where, "minecraft:block.snow.break", 1.5f, 0.7f);
		}
	}

	/** A big snowball: damage, knockback, frost and a short slow. */
	public void snowball(ServerLevel level, LivingEntity thrower, Vec3 from, Vec3 to, float damage, float size) {
		Vec3 start = lob(from, to, SNOWBALL_SPEED, SNOWBALL_GRAVITY);
		props.add(new Snowball(level, thrower, from, start, SNOWBALL_GRAVITY, 80, damage, size, (player, velocity) -> {
			KrampusEffects.throwBack(player, player.position().subtract(velocity), 0.45, 0.25);
			player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1), thrower);
			frost(player, 70, 260);
		}));
	}

	/** A Bridge snowman's: so fast that only the first thing on its way within a tick counts. */
	public void bridgeSnowball(ServerLevel level, BridgeConfig config, LivingEntity thrower, Vec3 from, BridgeThrow thrown, float damage, float size, Hit hit) {
		Vec3 start = new Vec3(thrown.x(), thrown.y(), thrown.z());
		props.add(new Snowball(level, thrower, from, start, config.gravity(), config.mostTicks(), damage, size, hit) {
			@Override
			Optional<ServerPlayer> struck(List<ServerPlayer> foes, Vec3 next, BlockHitResult wall) {
				Vec3 end = wall.getType() == HitResult.Type.MISS ? next : wall.getLocation();
				return foes.stream().sorted(Comparator.comparingDouble(player -> player.distanceToSqr(at())))
						.filter(player -> !super.struck(List.of(player), end, wall).isEmpty()).findFirst();
			}

			/** A shield is held against where it came from: the ball itself may already be beside the player. */
			@Override
			DamageSource damageTo(ServerPlayer player) {
				Vec3 source = player.position().subtract(velocity);
				return new DamageSource(super.damageTo(player).typeHolder(), carrier, thrower) {
					@Override
					public Vec3 getSourcePosition() {
						return source;
					}
				};
			}

			@Override
			boolean tick(ServerLevel level, List<ServerPlayer> foes) {
				// Never into (and thereby loading) an unloaded chunk.
				return level.isLoaded(BlockPos.containing(at().add(velocity))) && super.tick(level, foes);
			}
		});
	}

	private static void frost(ServerPlayer player, int add, int most) {
		if (player.canFreeze() && !player.isOnFire()) {
			player.setTicksFrozen(Math.max(player.getTicksFrozen(), Math.min(most, player.getTicksFrozen() + add)));
		}
	}

	// ---- present bomb ----

	/** A gift box that lands, rattles for 1.5 s and explodes (no block damage). */
	public void bomb(ServerLevel level, LivingEntity blamed, Vec3 from, Vec3 to, float damage, float size) {
		Vec3 start = lob(from, to, 0.75, BOMB_GRAVITY);
		props.add(new Prop(level, "present_bomb", "fly", from, KrampusShapes.yawTo(start.x, start.z), size) {
			private static final double REACH = 3.4;
			private Vec3 velocity = start;
			private boolean landed;
			private boolean exploded;

			@Override
			boolean tick(ServerLevel level, List<ServerPlayer> foes) {
				if (exploded) {
					return !played();
				}
				if (landed) {
					if (age % 4 == 0) {
						level.sendParticles(ParticleTypes.SMOKE, at().x, at().y + 1, at().z, 2, 0.05, 0.05, 0.05, 0.01);
						KrampusEffects.circle(level, KrampusEffects.RED, at(), REACH, 0.7);
						KrampusEffects.sound(level, at(), "minecraft:block.note_block.hat", 1f, 1f + age % 40 / 40f);
					}
					if (played()) {
						explode(level, foes);
					}
					return true;
				}
				Vec3 next = at().add(velocity);
				BlockHitResult wall = wall(level, at(), next, carrier);
				if (wall.getType() != HitResult.Type.MISS || age > 80) {
					Vec3 where = wall.getType() == HitResult.Type.MISS ? next : wall.getLocation();
					Vec3 ground = KrampusEffects.ground(level, where.subtract(velocity.scale(0.2)), carrier);
					moveTo(ground == null ? where : ground);
					landed = true;
					play("fuse");
					KrampusEffects.sound(level, at(), "minecraft:entity.tnt.primed", 1.5f, 1.2f);
					return true;
				}
				moveTo(next);
				velocity = velocity.add(0, -BOMB_GRAVITY, 0);
				return true;
			}

			private void explode(ServerLevel level, List<ServerPlayer> foes) {
				exploded = true;
				play("explode");
				Vec3 at = at().add(0, 0.5, 0);
				level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 4, 0.8, 0.5, 0.8, 0);
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y, at.z, 15, 1, 0.8, 1, 0.1);
				KrampusEffects.sound(level, at, "minecraft:entity.generic.explode", 1.6f, 1.1f);
				for (ServerPlayer player : foes) {
					double distance = player.position().add(0, 0.9, 0).distanceTo(at);
					if (distance < REACH + 0.3 && wall(level, at, player.getEyePosition(), carrier).getType() == HitResult.Type.MISS) {
						float share = (float) (1 - 0.5 * distance / REACH);
						player.hurtServer(level, blamed.damageSources().explosion(carrier, blamed), damage * share);
						KrampusEffects.throwBack(player, at, 0.9, 0.45);
					}
				}
			}
		});
	}

	// ---- ice patch ----

	/** An icy area that slows players standing in it and gradually freezes them. */
	public void ice(ServerLevel level, LivingEntity owner, Vec3 near, float size) {
		Vec3 ground = KrampusEffects.ground(level, near, owner);
		if (ground == null) {
			return;
		}
		props.add(new Prop(level, "ice_patch", "grow", ground.add(0, 0.02, 0), owner.getRandom().nextInt(4) * 90f, size) {
			private static final int LIFE = 160;
			private boolean melting;

			@Override
			boolean tick(ServerLevel level, List<ServerPlayer> foes) {
				if (melting) {
					return !played();
				}
				if (age > LIFE) {
					melting = true;
					play("melt");
					return true;
				}
				if (played() && age < 20) {
					play("idle");
				}
				if (age % 5 == 0) {
					level.sendParticles(ParticleTypes.SNOWFLAKE, at().x, at().y + 0.2, at().z, 4, size * 0.7, 0.1, size * 0.7, 0.01);
				}
				for (ServerPlayer player : foes) {
					double dy = player.getY() - at().y;
					// The sheet is 3 blocks wide as modelled.
					if (dy > -0.7 && dy < 0.6 && Math.abs(player.getX() - at().x) < 1.5 * size
							&& Math.abs(player.getZ() - at().z) < 1.5 * size) {
						frost(player, 6, 260); // thaws 2 per tick
						if (age % 10 == 0) {
							player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 25, 2, false, false), owner);
						}
					}
				}
				return true;
			}
		});
	}

	// ---- ghost reindeer ----

	/**
	 * One ghost of a Stampede, running straight through everything.
	 *
	 * @param hit players already hit by this Stampede, shared by its ghosts
	 */
	public void ghost(ServerLevel level, LivingEntity owner, Vec3 from, float yaw, float damage, float size, Set<UUID> hit) {
		double radians = Math.toRadians(yaw);
		Vec3 way = new Vec3(-Math.sin(radians), 0, Math.cos(radians));
		props.add(new Prop(level, "ghost_reindeer", "spawn", from, yaw, size) {
			private static final int RUN_TICKS = 34;
			private static final double SPEED = 0.85;
			private boolean leaving;

			@Override
			boolean tick(ServerLevel level, List<ServerPlayer> foes) {
				if (leaving) {
					return !played();
				}
				if (age <= 8) {
					return true;
				}
				if (age == 9) {
					play("run");
				}
				Vec3 next = at().add(way.scale(SPEED));
				Vec3 ground = KrampusEffects.ground(level, next, carrier);
				moveTo(ground == null ? next : new Vec3(next.x, ground.y, next.z));
				level.sendParticles(ParticleTypes.SOUL, at().x, at().y + 0.6, at().z, 1, 0.4, 0.4, 0.4, 0.02);
				if (age % 5 == 0) {
					KrampusEffects.sound(level, at(), "minecraft:entity.horse.gallop", 1f, 0.6f);
				}
				AABB body = new AABB(at().x - 0.8, at().y, at().z - 0.8, at().x + 0.8, at().y + 2.4, at().z + 0.8).inflate(0.2);
				for (ServerPlayer player : foes) {
					if (body.intersects(player.getBoundingBox()) && hit.add(player.getUUID())) {
						if (player.hurtServer(level, owner.damageSources().mobAttack(owner), damage)) {
							KrampusEffects.throwBack(player, player.position().subtract(way), 1.1, 0.4);
						}
						KrampusEffects.sound(level, at(), "minecraft:entity.vex.hurt", 1f, 0.6f);
					}
				}
				if (age > RUN_TICKS) {
					leaving = true;
					play("despawn");
				}
				return true;
			}
		});
	}

	// ---- crossbow bolt ----

	/**
	 * A Gingerbread Arbalist's bolt: flies straight and fast, hurts the first player on its way and pushes them back a
	 * little ({@code push}; 0: not at all, not even as much as any hit does). Gone when it hits something or has flown {@code ticks}.
	 *
	 * @param size of the bolt's model (a charged shot is bigger)
	 */
	public void bolt(ServerLevel level, LivingEntity shooter, Vec3 from, Vec3 to, double speed, int ticks, float damage,
			float size, double push) {
		Vec3 velocity = to.subtract(from).normalize().scale(speed);
		props.add(new Prop(level, "gingerbread_bolt", "fly", from, KrampusShapes.yawTo(velocity.x, velocity.z), size) {
			@Override
			boolean tick(ServerLevel level, List<ServerPlayer> foes) {
				Vec3 next = at().add(velocity);
				if (age > ticks || !level.isLoaded(BlockPos.containing(next))) {
					return false;
				}
				BlockHitResult wall = wall(level, at(), next, carrier);
				Vec3 end = wall.getType() == HitResult.Type.MISS ? next : wall.getLocation();
				Optional<ServerPlayer> struck = foes.stream()
						.filter(player -> {
							AABB body = player.getBoundingBox().inflate(0.3);
							return body.contains(at()) || body.clip(at(), end).isPresent();
						})
						.min(Comparator.comparingDouble(player -> player.distanceToSqr(at())));
				if (struck.isPresent()) {
					ServerPlayer player = struck.get();
					Vec3 source = player.position().subtract(velocity);
					DamageSource hurt = new DamageSource(shooter.damageSources().mobProjectile(carrier, shooter).typeHolder(),
							carrier, shooter) {
						@Override
						public Vec3 getSourcePosition() {
							return source; // a shield is held against where it came from
						}
					};
					// Without push only the damage (user, 2026-12-12).
					if (push <= 0) {
						KrampusEffects.hurtInPlace(player, level, hurt, damage);
					} else if (player.hurtServer(level, hurt, damage)) {
						KrampusEffects.throwBack(player, source, push, 0.2 + push * 0.25);
					}
					KrampusEffects.sound(level, player.position(), "minecraft:entity.arrow.hit_player", 1f, 0.8f);
					return false;
				}
				if (wall.getType() != HitResult.Type.MISS) {
					level.sendParticles(ParticleTypes.CRIT, end.x, end.y, end.z, 8, 0.1, 0.1, 0.1, 0.2);
					KrampusEffects.sound(level, end, "minecraft:entity.arrow.hit", 1f, 0.9f);
					return false;
				}
				level.sendParticles(size > 1.2f ? ParticleTypes.ENCHANTED_HIT : ParticleTypes.CRIT, at().x, at().y, at().z,
						1, 0, 0, 0, 0);
				moveTo(next);
				return true;
			}
		});
	}
}
