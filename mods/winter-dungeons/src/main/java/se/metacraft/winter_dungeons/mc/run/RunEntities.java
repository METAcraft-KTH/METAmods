package se.metacraft.winter_dungeons.mc.run;

import se.metacraft.winter_dungeons.core.run.RunMobTag;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Run entities (SPEC.md section 16): what a Room puts into the world for one Run (cart, displays, presents, ...).
 * Tagged {@link RunMobTag#ENTITY} and with the Run; never saved ({@code EntityMixin}), and gone when the Run ends.
 * Because they aren't saved they also vanish if their chunk unloads, so a Room that needs them keeps it loaded.
 */
public final class RunEntities {
	private RunEntities() {
	}

	/** Makes the entity this Run's and adds it to the world. */
	public static void add(ServerLevel level, Entity entity, UUID run) {
		entity.addTag(RunMobTag.ENTITY);
		entity.addTag(RunMobTag.of(run));
		level.addFreshEntity(entity);
	}

	/** Removes everything the Run put into the world. */
	public static int runEnded(MinecraftServer server, UUID run) {
		String tag = RunMobTag.of(run);
		List<Entity> mine = new ArrayList<>();
		for (ServerLevel level : server.getAllLevels()) {
			for (Entity entity : level.getAllEntities()) {
				if (RunMobTag.isRunEntity(entity.entityTags()) && entity.entityTags().contains(tag)) {
					mine.add(entity);
				}
			}
		}
		mine.forEach(Entity::discard);
		return mine.size();
	}

	/** A Run entity whose Run is over (it can only come from outside, such as a copied region) goes. */
	public static void onEntityLoad(Entity entity, ServerLevel level) {
		DungeonsServer state = DungeonsServer.current();
		if (state != null && RunMobTag.isRunEntity(entity.entityTags())
				&& RunMobTag.leftOver(entity.entityTags(), state.runs()::isActive).isPresent()) {
			removeSoon(entity);
		}
	}

	/** Removes it next tick: discarding inside the load callback is unsafe. */
	static void removeSoon(Entity entity) {
		DungeonsServer.get().leftOverEntities().add(entity);
	}

	public static void tick() {
		List<Entity> leftOver = DungeonsServer.get().leftOverEntities();
		if (!leftOver.isEmpty()) {
			List.copyOf(leftOver).forEach(Entity::discard);
			leftOver.clear();
		}
	}
}
