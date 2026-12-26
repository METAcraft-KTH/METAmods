package se.metacraft.winter_dungeons.mc.run;

import net.minecraft.server.level.ServerPlayer;

/** Participants' items don't wear out during a Run (SPEC.md section 4). */
public final class Durability {
	private Durability() {
	}

	public static boolean kept(ServerPlayer player) {
		return player != null && player.hasAttached(RunController.PARTICIPANT);
	}
}
