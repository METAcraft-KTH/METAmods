package se.metacraft.endopening;

import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * The nebula hanging over the shaft: three flat horizontal layers, each smaller than the one behind it, the gas in each
 * churning slowly as its texture animates, all turning, quicker as the countdown runs out and spinning up when the portal
 * lights. The End shows through the pupil in its middle.
 */
final class Nebula {

	/**
	 * The lens's radius, as a share of the back layer's half-width: a little past the front layer's pupil (about 0.24 of its
	 * smaller width), so no sky shows between the End and the rim.
	 */
	private static final float PUPIL = 0.183f;
	/** Ticks each layer takes to grow in, and between one starting and the next, back to front. */
	private static final int GROW_TICKS = 40, GROW_STAGGER = 8;
	/** How far the lens sits above the middle layer: between it and the back one. */
	private static final float LENS_HEIGHT = 0.5f;

	/**
	 * The model is a plane with only its top, so each layer is two: one as it is, for anyone above, and one turned over, for
	 * the players below. Its underside showed a lattice of specks in some clients.
	 */
	private record Layer(ItemDisplayElement top, ItemDisplayElement bottom, float size, float spin, float height) {
	}

	private final Spectacle sky;
	private final List<Layer> layers;
	private final Lens lens;
	private float spin;

	Nebula(Spectacle sky) {
		this.sky = sky;
		// All turning the same way, each nearer one a little faster. Seen from below, the largest at the back (highest) and
		// each smaller one in front of it; the game draws translucent layers furthest first, so this is also the order they
		// are drawn in. Only a block apart: further, and from an angle their middles no longer line up.
		layers = List.of(
				layer("nebula_back", 115, 0.12f, 1),
				layer("nebula_mid", 100, 0.22f, 0),
				layer("nebula_front", 80, 0.32f, -1)
		);
		// In the middle of the stack: the back layer is hidden behind the End, and the nearer layers frame it.
		var back = layers.getFirst();
		lens = new Lens(sky, new Vec3(0, Spectacle.NEBULA_HEIGHT + LENS_HEIGHT, 0), back.size * PUPIL);
	}

	/**
	 * Translucent things are drawn back to front by where their entities are, so each layer's entity is put at its own height;
	 * with them sharing one the order is a toss-up every frame and the layers flicker. The game also culls a display by its
	 * box, which is a point unless set, so the whole layer would vanish whenever its middle left the view.
	 */
	private Layer layer(String model, float size, float spin, float height) {
		var top = sky.item(model);
		var bottom = sky.item(model);
		for (var display : new ItemDisplayElement[]{top, bottom}) {
			display.setOffset(new Vec3(0, Spectacle.NEBULA_HEIGHT + height, 0));
			display.setDisplayWidth(size * 1.6f);
			display.setDisplayHeight(size * 0.6f);
		}
		return new Layer(top, bottom, size, spin, height);
	}

	void update() {
		float progress = sky.progress, collapse = sky.collapse;
		float flare = sky.lit < 0 ? 0 : (float) Math.exp(-sky.lit / 40.0);
		spin += (0.2f + 0.8f * progress * progress + 3 * flare + 12 * collapse) * Spectacle.STEP;
		// The pupil is in the front layer, the last to grow in, so the disc grows in with it rather than with the back layer.
		float pupilGrow = Easing.smooth((sky.age - (layers.size() - 1) * GROW_STAGGER) / (float) GROW_TICKS);
		float back = layers.getFirst().size * (0.55f + 0.45f * progress) * pupilGrow * (1 - collapse);
		lens.update(back / 2 * PUPIL, 0);
		for (int i = 0; i < layers.size(); i++) {
			var layer = layers.get(i);
			// Each layer grows out of nothing where it hangs, back to front, as if condensing out of the sky.
			float grow = Easing.smooth((sky.age - i * GROW_STAGGER) / (float) GROW_TICKS);
			float size = layer.size * (0.55f + 0.45f * progress) * grow * (1 - collapse);
			var turn = new Quaternionf().rotateY((float) Math.toRadians(spin * layer.spin));
			for (var display : new ItemDisplayElement[]{layer.top, layer.bottom}) {
				if (size < 0.05f) {
					display.setScale(new Vector3f(0.001f));
				} else {
					display.setLeftRotation(display == layer.top ? turn : new Quaternionf(turn).rotateX((float) Math.PI));
					display.setScale(new Vector3f(size, 1, size));
				}
				display.startInterpolationIfDirty();
			}
		}
	}
}
