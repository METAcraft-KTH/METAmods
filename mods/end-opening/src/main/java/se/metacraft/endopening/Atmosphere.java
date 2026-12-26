package se.metacraft.endopening;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What players near the site see on their own screens: night, no rain and a violet tint. */
final class Atmosphere {

	private static final int TINT_STEPS = 10, FADE_STEPS = 12;

	private final NightSky nightSky = new NightSky();
	private final ClearSky clearSky = new ClearSky();

	/** {@code night}, {@code tint} and {@code flash} are how much of each the event calls for at the moment, 0 to 1, before nearness. */
	void tick(MinecraftServer server, long now, @Nullable BlockPos portal, float night, float tint, float flash) {
		nightSky.tick(server, now, portal, night);
		clearSky.tick(server, now, portal, night);
		screen(server, portal, tint, flash);
	}

	/**
	 * A post effect can't be given a strength from the server, so the pack has a few of each, from faint to full: the violet
	 * tint and a flash of white. Each player is switched to the step of each nearest what they should have.
	 * Only this mod's own effects are touched.
	 */
	private static void screen(MinecraftServer server, @Nullable BlockPos portal, float tint, float flash) {
		for (var player : server.getPlayerList().getPlayers()) {
			var wanted = new HashSet<Identifier>();
			if (portal != null && player.level() == server.overworld()) {
				float near = Nearness.of(player, portal);
				want(wanted, "end_tint_", tint * near, TINT_STEPS);
				want(wanted, "end_flash_", flash * near, FADE_STEPS);
			}
			boolean changed = false;
			for (var effect : List.copyOf(player.getPostEffects())) {
				if (effect.getNamespace().equals(EndOpening.NAMESPACE) && !wanted.contains(effect)) {
					changed |= player.removePostEffect(effect);
				}
			}
			for (var effect : wanted) {
				if (!player.getPostEffects().contains(effect)) changed |= player.addPostEffect(effect);
			}
			if (changed) player.sendPostEffects();
		}
	}

	private static void want(Set<Identifier> wanted, String prefix, float strength, int steps) {
		int step = Math.round(strength * steps);
		if (step > 0) wanted.add(Identifier.fromNamespaceAndPath(EndOpening.NAMESPACE, prefix + (Math.min(step, steps) - 1)));
	}
}
