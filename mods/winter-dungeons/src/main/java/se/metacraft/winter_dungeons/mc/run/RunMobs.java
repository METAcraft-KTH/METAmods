package se.metacraft.winter_dungeons.mc.run;

import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.core.run.RunMobTag;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.boss.KrampusBoss;
import se.metacraft.winter_dungeons.mc.minion.KrampusMinions;
import se.metacraft.winter_dungeons.mc.mixin.MobAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Spawning and releasing Run mobs (SPEC.md section 7). Every mob a Run spawns, the Boss included,
 * goes through {@link #spawn}: tagged with the Run ID, persistent, scaled by permanent attribute modifiers,
 * and "clean" (adult, no random gear, no item pickup, no zombie reinforcements; the no-burn part is
 * {@code MobMixin}). When the Run ends, {@link #release} turns persistence off; mobs in unloaded chunks are
 * released by {@link #onEntityLoad}.
 */
public final class RunMobs {
	static final Identifier HEALTH_MODIFIER = id("run_health");
	static final Identifier DAMAGE_MODIFIER = id("run_damage");
	static final Identifier NO_REINFORCEMENTS = id("no_reinforcements");
	private static final List<EquipmentSlot> ARMOUR =
			List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
	/** Special multiplier 0: no random armour, enchantments, loot pickup or leader-zombie bonuses. */
	private static final DifficultyInstance CLEAN = new DifficultyInstance(Difficulty.PEACEFUL, 0, 0, 0f);

	/** Whether each type looked at so far creates a {@link Mob}. */
	private static final Map<EntityType<?>, Boolean> IS_MOB = new HashMap<>();
	private static Set<String> mobTypeIds;

	private RunMobs() {
	}

	/**
	 * Spawns one Run mob at an exact position and adds it to the world.
	 *
	 * @param health max health multiplier (1 = vanilla), applied as a permanent modifier
	 * @param damage attack damage multiplier (1 = vanilla); mobs without melee attack damage are unaffected
	 * @param prepare done to the mob before it is added, e.g. {@link RunScores#counted}
	 * @return the mob, or empty if the type isn't a mob or vanilla refused it (e.g. a hostile mob on Peaceful)
	 */
	public static Optional<Mob> spawn(ServerLevel level, EntityType<?> type, Point at, UUID runId, double health, double damage,
			java.util.function.UnaryOperator<Mob> prepare) {
		BlockPos block = BlockPos.containing(at.x(), at.y(), at.z());
		level.getChunk(block); // make sure the chunk is loaded, like /summon expects
		// Vanilla's checks apply: e.g. hostile mobs aren't created on Peaceful (ops are warned at Run start).
		Entity entity = type.create(level, EntitySpawnReason.TRIGGERED);
		if (!(entity instanceof Mob mob)) {
			if (entity != null) {
				entity.discard();
			}
			return Optional.empty();
		}
		return spawn(level, prepare.apply(mob), at, runId, health, damage);
	}

	/** Like the spawn by type, for a mob made by the caller (Krampus and his snowmen). */
	public static Optional<Mob> spawn(ServerLevel level, Mob mob, Point at, UUID runId, double health, double damage) {
		if (level.getDifficulty() == Difficulty.PEACEFUL && !mob.getType().isAllowedInPeaceful()) {
			mob.discard();
			return Optional.empty();
		}
		mob.snapTo(at.x(), at.y(), at.z(), at.yaw(), 0f);
		mob.setYHeadRot(at.yaw());
		mob.setYBodyRot(at.yaw());
		// Zombies decide baby / chicken jockey from the group data: never.
		SpawnGroupData group = mob instanceof Zombie ? new Zombie.ZombieGroupData(false, false) : null;
		mob.finalizeSpawn(level, CLEAN, EntitySpawnReason.TRIGGERED, group);
		makeClean(mob);
		scale(mob, health, damage);
		mob.setPersistenceRequired();
		mob.addTag(RunMobTag.MARK);
		mob.addTag(RunMobTag.of(runId));
		level.addFreshEntity(mob);
		return Optional.of(mob);
	}

	/** Spawns {@code count} mobs at one position. */
	public static int spawn(ServerLevel level, EntityType<?> type, Point at, UUID runId, int count, double health, double damage) {
		int spawned = 0;
		for (int i = 0; i < count; i++) {
			// Spawn points' mobs count for the Run's rank once they are there.
			if (spawn(level, type, at, runId, health, damage, RunScores::counted).isPresent()) {
				spawned++;
			}
		}
		RunScores.expectMobs(runId, spawned);
		return spawned;
	}

	/** Adult, no random armour, no random zombie weapons, no jockey riders, no item pickup, no reinforcements. */
	private static void makeClean(Mob mob) {
		if (mob.isBaby()) {
			mob.setBaby(false);
		}
		for (Entity passenger : List.copyOf(mob.getPassengers())) {
			passenger.discard();
		}
		mob.ejectPassengers();
		// No vanilla mob spawns with armour by default, so any armour is random gear.
		for (EquipmentSlot slot : ARMOUR) {
			mob.setItemSlot(slot, ItemStack.EMPTY);
		}
		// Zombies, husks and drowned get random weapons/tridents/shells; a zombified piglin's sword is its kit.
		if (mob instanceof Zombie && !(mob instanceof ZombifiedPiglin)) {
			mob.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
			mob.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
		}
		mob.setCanPickUpLoot(false);
		AttributeInstance reinforcements = mob.getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE);
		if (reinforcements != null) {
			// x (1 + -1) = 0 whatever else is added later.
			reinforcements.addOrReplacePermanentModifier(
					new AttributeModifier(NO_REINFORCEMENTS, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	/** Max health and attack damage x multiplier, as permanent modifiers (saved with the mob); full health. */
	static void scale(Mob mob, double health, double damage) {
		multiply(mob, Attributes.MAX_HEALTH, HEALTH_MODIFIER, health);
		multiply(mob, Attributes.ATTACK_DAMAGE, DAMAGE_MODIFIER, damage);
		mob.setHealth(mob.getMaxHealth());
	}

	private static void multiply(Mob mob, Holder<Attribute> attribute, Identifier modifier, double multiplier) {
		AttributeInstance instance = mob.getAttribute(attribute);
		if (instance != null && multiplier != 1.0) {
			instance.addOrReplacePermanentModifier(
					new AttributeModifier(modifier, multiplier - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	/**
	 * Turns off persistence of every loaded mob of this Run. Mobs in unloaded chunks follow on load. Krampus, his
	 * minions and the maze's mobs vanish instead.
	 */
	static int release(MinecraftServer server, UUID runId) {
		String tag = RunMobTag.of(runId);
		int released = 0;
		for (ServerLevel level : server.getAllLevels()) {
			List<Mob> mobs = new ArrayList<>();
			for (Entity entity : level.getAllEntities()) {
				if (entity instanceof Mob mob && mob.entityTags().contains(tag)) {
					mobs.add(mob);
				}
			}
			for (Mob mob : mobs) {
				if (mob instanceof KrampusBoss boss) {
					if (!boss.isDeadOrDying()) {
						boss.vanish(level);
					}
				} else if (mob.entityTags().contains(KrampusMinions.TAG) || mob.entityTags().contains(RunMobTag.VANISHES)) {
					mob.discard();
				} else {
					release(mob, tag);
					released++;
				}
			}
		}
		return released;
	}

	/** Chunk-load fix-up: a mob whose Run tag names a Run that is no longer active is released. */
	public static void onEntityLoad(Entity entity, ServerLevel level) {
		if (!(entity instanceof Mob mob)) {
			return;
		}
		DungeonsServer state = DungeonsServer.current();
		Predicate<UUID> active = state == null ? run -> false : state.runs()::isActive;
		RunMobTag.leftOver(mob.entityTags(), active).ifPresent(tag -> {
			if (state != null && mob.entityTags().contains(RunMobTag.VANISHES)) {
				RunEntities.removeSoon(mob);
			} else {
				release(mob, tag);
			}
		});
	}

	/**
	 * Vanilla despawning takes over. The Run tag is removed so this happens once (a name tag later still
	 * makes the mob persistent); {@link RunMobTag#MARK} stays.
	 */
	private static void release(Mob mob, String runTag) {
		((MobAccessor) mob).dungeons$setPersistenceRequired(false);
		mob.removeTag(runTag);
	}

	/** Whether the type creates a {@link Mob}: only creating one tells. */
	private static synchronized boolean isMob(MinecraftServer server, EntityType<?> type) {
		return IS_MOB.computeIfAbsent(type, t -> {
			Entity entity;
			try {
				// Ignore checks, so the answer doesn't depend on the world difficulty.
				entity = t.create(server.overworld(), new EntitySpawnRequest(EntitySpawnReason.COMMAND, true));
			} catch (RuntimeException e) {
				return false;
			}
			if (entity != null) {
				entity.discard();
			}
			return entity instanceof Mob;
		});
	}

	/**
	 * Entity type ids that create a {@link Mob} (spawn point types), sorted. Worked out once per game, which takes half a
	 * second: only for command suggestions, never during a Run.
	 */
	public static synchronized Set<String> mobTypeIds(MinecraftServer server) {
		if (mobTypeIds == null) {
			Set<String> ids = new TreeSet<>();
			for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
				if (isMob(server, type)) {
					ids.add(BuiltInRegistries.ENTITY_TYPE.getKey(type).toString());
				}
			}
			mobTypeIds = Collections.unmodifiableSet(ids);
		}
		return mobTypeIds;
	}

	/** The mob type for a spawn point's type id, if it is one. */
	public static Optional<EntityType<?>> mobType(MinecraftServer server, String typeId) {
		Identifier id = Identifier.tryParse(typeId);
		return Optional.ofNullable(id).<EntityType<?>>flatMap(BuiltInRegistries.ENTITY_TYPE::getOptional)
				.filter(type -> isMob(server, type));
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, path);
	}
}
