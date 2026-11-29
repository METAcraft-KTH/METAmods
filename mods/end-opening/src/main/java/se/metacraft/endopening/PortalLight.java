package se.metacraft.endopening;

import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The ignition: light rising from the portal's edges as it lights, shooting up and overshooting a little, with lightning
 * round the rim for the first moments. The light is the pack's portal beam model, four glowing planes leaning out from the
 * portal's sides, its texture animating on its own.
 */
final class PortalLight {

	/** The model's planes stand 12.5 of its 16ths out from its middle: this puts them on the portal's edges, 1.5 blocks out. */
	private static final float SCALE = 1.5f / (12.5f / 16);
	/** Where the portal's surface is, over the frame's middle. */
	private static final float PORTAL_SURFACE = 0.8f;
	/** Ticks after lighting that lightning strikes round the rim, and how far out from the axis. */
	private static final int LIGHTNING_TICKS = 30;
	private static final double LIGHTNING_FROM = 14, LIGHTNING_TO = 28;

	private final Spectacle sky;
	private final Vector3f frame;
	private final ItemDisplayElement beam;

	PortalLight(Spectacle sky, Vector3f frame) {
		this.sky = sky;
		this.frame = frame;
		beam = sky.item("portal_beam");
		// The model's base is its middle, so standing it on the portal's surface puts the light's foot at the edges.
		beam.setOffset(new Vec3(frame.x, frame.y + PORTAL_SURFACE, frame.z));
		beam.setDisplayWidth(6);
		beam.setDisplayHeight(4);
		// Always its full width round the portal, only ever as tall as the light is, so lighting it only raises it.
		beam.setScale(new Vector3f(SCALE, 0.001f, SCALE));
	}

	void update() {
		long lit = sky.lit;
		float grow = lit < 0 ? 0 : 1 - (float) Math.pow(1 - Math.min(1, lit / 6f), 3);
		float overshoot = lit < 0 ? 0 : 1 + 0.25f * (float) Math.exp(-lit / 8.0);
		float height = grow * overshoot * (1 - sky.collapse);
		beam.setScale(new Vector3f(SCALE, Math.max(0.001f, SCALE * height), SCALE));
		beam.startInterpolationIfDirty();
		if (lit >= 0 && lit <= LIGHTNING_TICKS && lit / Spectacle.STEP % 2 == 0) strike();
	}

	/** Lightning somewhere round the rim, for show only: it burns nothing. */
	private void strike() {
		var attachment = sky.getAttachment();
		if (attachment == null) return;
		var level = attachment.getWorld();
		var random = level.getRandom();
		var centre = attachment.getPos().add(frame.x, 0, frame.z);
		double angle = random.nextDouble() * Math.PI * 2, distance = LIGHTNING_FROM + random.nextDouble() * (LIGHTNING_TO - LIGHTNING_FROM);
		int x = (int) Math.floor(centre.x + Math.cos(angle) * distance), z = (int) Math.floor(centre.z + Math.sin(angle) * distance);
		var bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
		if (bolt == null) return;
		bolt.setVisualOnly(true);
		bolt.snapTo(x + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z + 0.5);
		level.addFreshEntity(bolt);
	}
}
