package se.metacraft.winter_dungeons.mc;

import net.minecraft.world.damagesource.DamageSource;

/** Krampus and his minions hit the same on every server difficulty; only the Dungeon's counts (SPEC.md section 5). */
public final class ServerDifficulty {
	private ServerDifficulty() {
	}

	public static boolean ignoredBy(DamageSource source) {
		return source.getEntity() instanceof KrampusBoss || source.getEntity() instanceof KrampusMinion;
	}
}
