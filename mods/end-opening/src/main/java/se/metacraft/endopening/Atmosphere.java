package se.metacraft.endopening;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** What players near the site see on their own screens: night and a violet tint. */
final class Atmosphere {

	private static final int TINT_STEPS = 10;

	private final NightSky nightSky = new NightSky();

	/** {@code night} and {@code tint} are how much of each the event calls for at the moment, 0 to 1, before nearness. */
	void tick(MinecraftServer server, long now, @Nullable BlockPos portal, float night, float tint) {
		nightSky.tick(server, now, portal, night);
		tint(server, portal, tint);
	}

	/**
	 * A post effect can't be given a strength from the server, so the pack has ten of them, from faint to full, and each
	 * player is switched to the one nearest what they should have. Only this mod's own effects are touched.
	 */
	private static void tint(MinecraftServer server, @Nullable BlockPos portal, float tint) {
		for (var player : server.getPlayerList().getPlayers()) {
			Identifier wanted = null;
			if (tint > 0 && portal != null && player.level() == server.overworld()) {
				int step = Math.round(tint * Nearness.of(player, portal) * TINT_STEPS);
				if (step > 0) wanted = Identifier.fromNamespaceAndPath(EndOpening.NAMESPACE, "end_tint_" + (Math.min(step, TINT_STEPS) - 1));
			}
			boolean changed = false;
			for (var effect : List.copyOf(player.getPostEffects())) {
				if (effect.getNamespace().equals(EndOpening.NAMESPACE) && !effect.equals(wanted)) {
					changed |= player.removePostEffect(effect);
				}
			}
			if (wanted != null && !player.getPostEffects().contains(wanted)) {
				changed |= player.addPostEffect(wanted);
			}
			if (changed) player.sendPostEffects();
		}
	}
}
