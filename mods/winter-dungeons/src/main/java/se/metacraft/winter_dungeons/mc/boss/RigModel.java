package se.metacraft.winter_dungeons.mc.boss;

import com.mojang.math.Transformation;
import se.metacraft.winter_dungeons.core.boss.Rig;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.mixin.DisplayAccessor;
import se.metacraft.winter_dungeons.mc.mixin.ItemDisplayAccessor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What players see of a rigged mob or prop: one item display per bone, riding a carrier so it moves with it on
 * vanilla clients, showing an item model from the resource pack. Never saved.
 */
public final class RigModel {
	private static final int INTERPOLATION_TICKS = 2;
	private static final float VIEW_RANGE = 2f;
	private static final int NORMAL_TINT = 0xFFFFFF;
	private static final int HURT_TINT = 0xFF7070;
	private static final int IMMUNE_TINT = 0x8FB4FF;
	private static final int WARNING_TINT = 0xFF7A2A;
	/** Bones that are fire or glowing runes: always fully lit, never tinted. */
	private static final String GLOWING = "fx_";

	/** An item display that isn't written to the world. */
	private static class Bone extends Display.ItemDisplay {
		private Vector3f translation;
		private Quaternionf rotation;
		private Vector3f scale;

		private Bone(ServerLevel level) {
			super(EntityTypes.ITEM_DISPLAY, level);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	private final Entity carrier;
	private final String folder;
	private final float size;
	private final boolean ghost;
	private final Map<String, Bone> bones = new LinkedHashMap<>();
	private int shown = NORMAL_TINT;

	/** @param size 1 = as modelled */
	RigModel(ServerLevel level, Entity carrier, Rig rig, float size, Map<String, Rig.Placement> placements) {
		this.carrier = carrier;
		this.folder = rig.name() + "/";
		this.size = size;
		this.ghost = rig.name().startsWith("ghost");
		for (String name : rig.modelBones()) {
			Bone bone = new Bone(level);
			((ItemDisplayAccessor) bone).dungeons$setItemStack(item(name, NORMAL_TINT));
			DisplayAccessor display = (DisplayAccessor) bone;
			display.dungeons$setTransformationInterpolationDuration(INTERPOLATION_TICKS);
			display.dungeons$setViewRange(VIEW_RANGE);
			if (ghost || name.startsWith(GLOWING)) {
				display.dungeons$setBrightnessOverride(Brightness.FULL_BRIGHT);
			}
			bone.snapTo(carrier.getX(), carrier.getY(), carrier.getZ(), 0f, 0f);
			bones.put(name, bone);
		}
		move(placements);
		for (Bone bone : bones.values()) {
			level.addFreshEntity(bone);
			bone.startRiding(carrier, true, false);
		}
	}

	private ItemStack item(String bone, int tint) {
		ItemStack stack = new ItemStack(Items.PAPER);
		stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, folder + bone));
		if (tint != NORMAL_TINT) {
			stack.set(DataComponents.CUSTOM_MODEL_DATA,
					new CustomModelData(List.of(), List.of(), List.of(), List.of(tint)));
		}
		return stack;
	}

	/** Shows a new pose; clients glide there over the next ticks. Only changed bones are sent. */
	void move(Map<String, Rig.Placement> placements) {
		move(placements, new Vector3f());
	}

	/** Like {@link #move(Map)}, with the whole model pushed aside by {@code offset} blocks. */
	void move(Map<String, Rig.Placement> placements, Vector3f offset) {
		bones.forEach((name, bone) -> {
			Rig.Placement to = placements.get(name);
			// Riders sit on top of the carrier: take that height off again.
			Vector3f translation = new Vector3f(to.translation()).mul(size).add(offset)
					.sub(0, (float) (carrier.getPassengerRidingPosition(bone).y - carrier.getY()), 0);
			Vector3f scale = new Vector3f(to.scale()).mul(size);
			if (bone.translation != null && bone.translation.equals(translation, 2e-3f)
					&& bone.scale.equals(scale, 2e-3f) && bone.rotation.equals(to.rotation(), 2e-3f)) {
				return;
			}
			bone.translation = translation;
			bone.rotation = new Quaternionf(to.rotation());
			bone.scale = scale;
			((DisplayAccessor) bone).dungeons$setTransformation(
					new Transformation(bone.translation, bone.rotation, bone.scale, new Quaternionf()));
			// Sent even though the value stays 0: receiving it is what starts the client's interpolation.
			bone.getEntityData().set(DisplayAccessor.dungeons$interpolationStart(), 0, true);
		});
	}

	/** Red while hurt, blue while nothing can hurt him (item displays have no hurt flash of their own). */
	void show(boolean hurt, boolean immune) {
		show(hurt, immune, false);
	}

	/** Like {@link #show(boolean, boolean)}; orange as a warning. */
	void show(boolean hurt, boolean immune, boolean warning) {
		int tint = immune ? IMMUNE_TINT : hurt ? HURT_TINT : warning ? WARNING_TINT : NORMAL_TINT;
		if (tint == shown) {
			return;
		}
		shown = tint;
		bones.forEach((name, bone) -> {
			if (!name.startsWith(GLOWING)) {
				((ItemDisplayAccessor) bone).dungeons$setItemStack(item(name, tint));
			}
		});
	}

	void discard() {
		bones.values().forEach(Entity::discard);
		bones.clear();
	}
}
