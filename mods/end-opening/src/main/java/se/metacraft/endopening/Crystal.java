package se.metacraft.endopening;

import eu.pb4.polymer.virtualentity.api.elements.EntityElement;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * What lights the portal: an End crystal forms in the nebula's pupil as the last eyes come down, and when the last is in, its
 * beam strikes down the shaft into the frame, and the portal lights. It stays, beam and all, until the sky collapses. The
 * crystal is only shown, never in the world, so nothing can break it.
 */
final class Crystal {

	/** Ticks before the last eye is in that the crystal forms, and from then to the portal lighting. */
	static final int FORMS = 30, STRIKE = 50;
	/** How far under the nebula's middle the crystal hangs: in the pupil, just below the front layer. */
	private static final float BELOW_NEBULA = 4;

	private final Spectacle sky;
	private final Vector3f frame;
	private @Nullable EntityElement<EndCrystal> crystal;
	private boolean striking;

	Crystal(Spectacle sky, Vector3f frame) {
		this.sky = sky;
		this.frame = frame;
	}

	void update() {
		var attachment = sky.getAttachment();
		if (attachment == null) return;
		var level = attachment.getWorld();
		boolean shown = !sky.isCollapsing() && sky.animating >= Eyes.ALL_IN - FORMS;
		if (shown && crystal == null) {
			crystal = new EntityElement<>(EntityTypes.END_CRYSTAL, level);
			crystal.entity().setShowBottom(false);
			crystal.setOffset(new Vec3(0, Spectacle.NEBULA_HEIGHT - BELOW_NEBULA, 0));
			sky.addElement(crystal);
			var at = attachment.getPos().add(0, Spectacle.NEBULA_HEIGHT - BELOW_NEBULA, 0);
			level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.AMBIENT, 8f, 0.5f);
		} else if (!shown && crystal != null) {
			sky.removeElement(crystal);
			crystal = null;
			striking = false;
		}
		if (crystal != null && !striking && sky.animating >= Eyes.ALL_IN) {
			var portal = attachment.getPos().add(frame.x, frame.y, frame.z);
			crystal.entity().setBeamTarget(BlockPos.containing(portal));
			striking = true;
			level.playSound(null, portal.x, portal.y, portal.z, SoundEvents.END_GATEWAY_SPAWN, SoundSource.AMBIENT, 6f, 0.8f);
		}
	}
}
