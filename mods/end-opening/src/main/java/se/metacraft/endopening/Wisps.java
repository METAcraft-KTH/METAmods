package se.metacraft.endopening;

import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Stars scattered well beyond the nebula, so the sky over the whole area feels touched rather than one spot of it. Each
 * faces the viewer and slowly turns; their textures twinkle, in a few variants out of step with each other. They are kept
 * within ordinary render distance of the shaft, and large, since at that distance anything a few blocks across is a pixel
 * or two.
 */
final class Wisps {

	private static final int COUNT = 28;
	/** How many twinkle variants each colour has in the pack, each starting at a different point of the twinkle. */
	private static final int VARIANTS = 4;

	private record Wisp(ItemDisplayElement display, float size, double phase, double turn) {
	}

	private final Spectacle sky;
	private final List<Wisp> wisps = new ArrayList<>();

	Wisps(Spectacle sky) {
		this.sky = sky;
		var random = new Random(4242);
		for (int i = 0; i < COUNT; i++) {
			double angle = random.nextDouble() * Math.PI * 2, distance = 80 + random.nextDouble() * 90;
			var at = new Vec3(Math.cos(angle) * distance, Spectacle.NEBULA_HEIGHT - 30 + random.nextDouble() * 70, Math.sin(angle) * distance);
			float size = 6 + random.nextFloat() * 6;
			var display = sky.item((random.nextInt(3) == 0 ? "wisp_teal_" : "wisp_violet_") + random.nextInt(VARIANTS));
			display.setBillboardMode(Display.BillboardConstraints.CENTER);
			display.setOffset(at);
			display.setDisplayWidth(size * 2);
			display.setDisplayHeight(size * 2);
			double turn = (random.nextBoolean() ? 1 : -1) * (0.004 + random.nextDouble() * 0.006);
			wisps.add(new Wisp(display, size, random.nextDouble() * Math.PI * 2, turn));
		}
	}

	void update() {
		for (int i = 0; i < wisps.size(); i++) {
			var wisp = wisps.get(i);
			// Growing in one after another, and shrinking away as the sky collapses.
			float size = wisp.size * Easing.smooth((sky.age - 40 - i * 6) / 80f) * (1 - sky.collapse);
			var display = wisp.display;
			if (size < 0.05f) {
				display.setScale(new Vector3f(0.001f));
			} else {
				display.setLeftRotation(new Quaternionf().rotateZ((float) (wisp.phase + sky.age * wisp.turn)));
				display.setScale(new Vector3f(size, size, 1));
			}
			display.startInterpolationIfDirty();
		}
	}
}
