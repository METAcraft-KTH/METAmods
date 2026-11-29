package se.metacraft.endopening;

import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The End itself showing through the nebula's pupil: the portal's starfield, drawn by the game's own End cube item model.
 * That draws a cube, so the disc is built of flat slabs in rows, a stepped circle like a circle in pixel art. The effect is
 * drawn in screen space, so the joins between slabs don't show.
 */
final class Lens {

	private static final int ROWS = 9;
	/** A slab's thickness, in blocks: thin enough to read as a disc, thick enough not to flicker against the layer. */
	private static final float THICKNESS = 0.05f;

	private final List<ItemDisplayElement> slabs = new ArrayList<>();

	/** {@code at} is where the disc's middle sits, from the holder; {@code reach} how far the disc may ever be from it. */
	Lens(Spectacle sky, Vec3 at, float reach) {
		for (int i = 0; i < ROWS; i++) {
			var slab = sky.item("lens");
			slab.setOffset(at);
			slab.setDisplayWidth(reach * 2);
			slab.setDisplayHeight(reach);
			slabs.add(slab);
		}
	}

	/** Shows the disc {@code radius} blocks across, its middle {@code drop} blocks below where it was put; nothing at 0. */
	void update(float radius, float drop) {
		float row = 2 * radius / ROWS;
		for (int i = 0; i < ROWS; i++) {
			var slab = slabs.get(i);
			// Each row as wide as the circle at its middle, so the steps sit inside the round edge rather than past it.
			float z = -radius + row * (i + 0.5f);
			float width = 2 * (float) Math.sqrt(Math.max(0, radius * radius - z * z));
			if (radius < 0.05f || width < 0.05f) {
				slab.setScale(new Vector3f(0.001f));
			} else {
				slab.setTranslation(new Vector3f(0, -drop, z));
				slab.setScale(new Vector3f(width, THICKNESS, row));
			}
			slab.startInterpolationIfDirty();
		}
	}
}
