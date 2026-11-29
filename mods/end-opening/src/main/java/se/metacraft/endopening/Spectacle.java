package se.metacraft.endopening;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Brightness;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Vector3f;

import java.util.List;

/**
 * Everything the event shows over the shaft, attached at the rim on the shaft's axis: the {@link Nebula}, the {@link Eyes}
 * under it, the {@link Wisps} round it and the {@link PortalLight} at the bottom. This keeps the time each part goes by,
 * and when the event is over collapses them all into the shaft.
 */
public class Spectacle extends ElementHolder {

	static final double NEBULA_HEIGHT = 70;
	/** Ticks between updates, which the client interpolates over. */
	static final int STEP = 2;
	static final float VIEW_RANGE = 10f;
	private static final int COLLAPSE_TICKS = 200;

	private final Nebula nebula;
	private final Eyes eyes;
	private final Crystal crystal;
	private final Wisps wisps;
	private final PortalLight light;

	/** How far the countdown has got, 0 to 1. */
	float progress;
	/** Ticks since the countdown ran out, or -1 before. */
	long animating = -1;
	/** Ticks since the portal lit, or -1 before. */
	long lit = -1;
	int age;
	/** 0 until the event is over, then easing up to 1 as it collapses. */
	float collapse;
	private int collapseAge = -1;

	/**
	 * {@code slots} are where each slot's eye sits once in the frame, {@code facings} the way each slot's frame block faces,
	 * and {@code frame} the frame's middle, all from the attachment.
	 */
	public Spectacle(List<Vector3f> slots, List<Direction> facings, Vector3f frame, int[] order) {
		nebula = new Nebula(this);
		eyes = new Eyes(this, slots, facings, frame, order);
		crystal = new Crystal(this, frame);
		wisps = new Wisps(this);
		light = new PortalLight(this, frame);
	}

	public void setGathering(float progress) {
		this.progress = Math.clamp(progress, 0f, 1f);
		animating = -1;
		lit = -1;
	}

	public void setAnimating(long elapsed) {
		progress = 1;
		animating = elapsed;
		lit = -1;
	}

	public void setLit(long elapsed) {
		progress = 1;
		animating = Long.MAX_VALUE / 2;
		lit = elapsed;
	}

	/** Collapses into the shaft and then removes itself. */
	public void collapse() {
		if (collapseAge < 0) collapseAge = 0;
	}

	boolean isCollapsing() {
		return collapseAge >= 0;
	}

	@Override
	protected void onTick() {
		age++;
		if (collapseAge >= 0 && ++collapseAge > COLLAPSE_TICKS) {
			destroy();
			return;
		}
		if (age % STEP != 0) return;
		collapse = collapseAge < 0 ? 0 : Easing.smooth(collapseAge / (float) COLLAPSE_TICKS);
		nebula.update();
		eyes.update();
		crystal.update();
		light.update();
		wisps.update();
	}

	/** One of the pack's glowing item models on a display of its own, hidden until placed, moving smoothly between updates. */
	ItemDisplayElement item(String model) {
		var stack = new ItemStack(Items.PAPER);
		stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(EndOpening.NAMESPACE, model));
		var display = new ItemDisplayElement(stack);
		display.setItemDisplayContext(ItemDisplayContext.NONE);
		display.setBrightness(new Brightness(15, 15));
		display.setViewRange(VIEW_RANGE);
		display.setInterpolationDuration(STEP);
		display.setScale(new Vector3f(0.001f));
		addElement(display);
		return display;
	}
}
