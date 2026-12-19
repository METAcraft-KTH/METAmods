package se.metacraft.endopening;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Brightness;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A frame-eye on its own: the vanilla eye, 8 by 3 by 8 pixels with the frame's own eye texture; the iris is its top. */
public final class FrameEye {

	/** How wide the model is at scale 1, in blocks. */
	private static final float MODEL_SIZE = 0.5f;

	private final ItemDisplayElement display;
	private Vector3f anchor = new Vector3f();

	public FrameEye(ElementHolder holder, float viewRange, int interpolation) {
		var stack = new ItemStack(Items.PAPER);
		stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(EndOpening.NAMESPACE, "frame_eye"));
		display = new ItemDisplayElement(stack);
		display.setItemDisplayContext(ItemDisplayContext.NONE);
		display.setBrightness(new Brightness(15, 15));
		display.setViewRange(viewRange);
		display.setInterpolationDuration(interpolation);
		display.setScale(new Vector3f(0.001f));
		holder.addElement(display);
	}

	/**
	 * Where the eye's entity sits, from the holder's origin, and the box round it that has to be in view for the game to draw
	 * it: a box from the anchor up, {@code width} across and {@code height} tall. {@link #place} is still from the origin.
	 */
	public void anchor(Vector3f anchor, float width, float height) {
		this.anchor = new Vector3f(anchor);
		display.setOffset(new Vec3(anchor.x, anchor.y, anchor.z));
		display.setDisplayWidth(width);
		display.setDisplayHeight(height);
	}

	/** {@code size} is how wide it is, in blocks. */
	public void place(Vector3f at, Quaternionf rotation, float size) {
		display.setTranslation(new Vector3f(at).sub(anchor));
		display.setLeftRotation(rotation);
		display.setScale(new Vector3f(size / MODEL_SIZE));
		display.startInterpolationIfDirty();
	}

	public void hide() {
		display.setScale(new Vector3f(0.001f));
		display.startInterpolationIfDirty();
	}
}
