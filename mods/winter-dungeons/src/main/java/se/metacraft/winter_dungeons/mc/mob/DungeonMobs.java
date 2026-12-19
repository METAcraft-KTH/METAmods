package se.metacraft.winter_dungeons.mc.mob;

import eu.pb4.polymer.core.api.entity.PolymerEntityUtils;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import se.metacraft.winter_dungeons.core.boss.MinionKind;
import se.metacraft.winter_dungeons.mc.DungeonsMod;

import java.util.EnumMap;
import java.util.Map;

/**
 * The entity types of the mod's own mobs, server-side (Polymer): data packs, selectors and other mods tell them from
 * vanilla's mobs. Clients see a model and hit a {@link HitStandIn}.
 */
public final class DungeonMobs {
	public static final EntityType<Monster> KRAMPUS = register("krampus");
	public static final EntityType<Monster> KRAMPUS_HITBOX = register("krampus_hitbox");
	/** The Evil Snowman of the Bridge; Krampus' is a {@link #minion}. */
	public static final EntityType<Monster> BRIDGE_SNOWMAN = register("bridge_snowman");
	public static final EntityType<Monster> GINGERBREAD_ARBALIST = register("gingerbread_arbalist");
	public static final EntityType<Monster> FROST_GOLEM = register("frost_golem");
	/** What carries the model of something thrown, frozen or called up ({@code KrampusProps}). */
	public static final EntityType<Display.ItemDisplay> PROP = register("prop", EntityType.Builder.<Display.ItemDisplay>createNothing(MobCategory.MISC)
			.sized(0, 0).clientTrackingRange(10).updateInterval(1));
	private static final Map<MinionKind, EntityType<Monster>> MINIONS = new EnumMap<>(MinionKind.class);

	static {
		for (MinionKind kind : MinionKind.values()) {
			MINIONS.put(kind, register(Identifier.parse(kind.id()).getPath()));
		}
	}

	private DungeonMobs() {
	}

	/** Registers them by loading this class. */
	public static void init() {
	}

	public static EntityType<Monster> minion(MinionKind kind) {
		return MINIONS.get(kind);
	}

	/**
	 * The box is a piglin's, as clients hit one ({@link HitStandIn}); every mob sets its own scale and attributes. Only a Run
	 * can make these mobs, so the type itself creates nothing.
	 */
	private static EntityType<Monster> register(String name) {
		EntityType<Monster> type = register(name, EntityType.Builder.<Monster>createNothing(MobCategory.MONSTER)
				.sized(0.6f, 1.95f).clientTrackingRange(8)
				.notInPeaceful());
		FabricDefaultAttributeRegistry.register(type, Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 32).add(Attributes.MOVEMENT_SPEED, 0.5).add(Attributes.FOLLOW_RANGE, 18));
		return type;
	}

	private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE,
				Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, name));
		EntityType<T> type = builder.noSummon().noSave().build(key);
		PolymerEntityUtils.registerType(type);
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, type);
	}
}
