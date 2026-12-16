package se.metacraft.winter_dungeons.mc.minion;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import se.metacraft.winter_dungeons.mc.boss.KrampusProps;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Who a {@link KrampusMinion} belongs to: Krampus, or the maze it lives in. */
public interface MinionHost {
	/** Whether its minions have no business here any more. */
	boolean isGone();

	/** Whom this minion fights. */
	List<ServerPlayer> foesOf(KrampusMinion minion, ServerLevel level);

	/** What its minions throw. */
	KrampusProps props();

	/** All of them. */
	Collection<KrampusMinion> minions();

	/** Where a minion that got lost returns to, if it has to. */
	Optional<Vec3> home();

	/** Whose doing an explosion of this minion's is. */
	LivingEntity blamedFor(KrampusMinion minion);

	/** A minion sings a Cursed Carol for everyone this close. */
	default void empower(KrampusMinion singer, double reach, int ticks) {
		for (KrampusMinion minion : minions()) {
			if (minion != singer && minion.distanceTo(singer) < reach) {
				minion.empower(ticks);
			}
		}
	}
}
