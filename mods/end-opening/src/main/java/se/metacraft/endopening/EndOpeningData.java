package se.metacraft.endopening;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import eu.pb4.polymer.virtualentity.api.attachment.ChunkAttachment;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.slf4j.Logger;
import se.metacraft.lib.util.SavedDataTypeCache;
import se.metacraft.portal_blocker.PortalBlockerSettings;
import se.metacraft.portal_blocker.PortalState;
import se.metacraft.portal_blocker.portal_type.PortalTypeRegistry;

import java.util.ArrayList;
import java.util.Optional;

/**
 * The event, saved per world. An admin prepares a stronghold, which carves the shaft down to it; everyone gathers there
 * until the countdown runs out, the frame's eyes fill in one at a time and the portal lights, and the End is open like in
 * vanilla. What the event changed at the frame is put back when it is stopped; the shaft stays until it is unprepared.
 */
public class EndOpeningData extends SavedData {

	private static final Logger LOGGER = LogUtils.getLogger();

	public enum Phase {
		NONE, PREPARING, PREPARED, GATHERING, ANIMATING, LIT, DONE;

		public static final Codec<Phase> CODEC = Codec.STRING.xmap(Phase::valueOf, Phase::name);
	}

	/** Ticks the night takes to fall as gathering starts, and to lift once the event is over. */
	private static final float NIGHT_TRANSITION = 200;
	/** How far out from the frame counts as being at the portal: the shaft, its rim and well round it. */
	private static final double GATHER_RADIUS = 64;

	public static EndOpeningData getInstance(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(SavedDataTypeCache.get(server, TYPE));
	}

	private static final SavedDataTypeCache.Type<EndOpeningData, MinecraftServer> TYPE = new SavedDataTypeCache.Type<>(
			server -> new SavedDataType<>(
					Identifier.fromNamespaceAndPath(EndOpening.NAMESPACE, "event"),
					() -> new EndOpeningData(server, null, Phase.NONE, 0, 0, 0, 0, null),
					RecordCodecBuilder.create(instance -> instance.group(
							BlockPos.CODEC.optionalFieldOf("portal").forGetter(data -> Optional.ofNullable(data.portal)),
							Phase.CODEC.optionalFieldOf("phase", Phase.NONE).forGetter(data -> data.phase),
							Codec.LONG.optionalFieldOf("phase_start", 0L).forGetter(data -> data.phaseStart),
							Codec.LONG.optionalFieldOf("phase_end", 0L).forGetter(data -> data.phaseEnd),
							Codec.INT.optionalFieldOf("revealed", 0).forGetter(data -> data.revealed),
							Codec.INT.optionalFieldOf("filled", 0).forGetter(data -> data.filled),
							Shaft.State.CODEC.optionalFieldOf("shaft").forGetter(data -> Optional.ofNullable(data.shaftState))
					).apply(instance, (portal, phase, start, end, revealed, filled, shaft) ->
							new EndOpeningData(server, portal.orElse(null), phase, start, end, revealed, filled, shaft.orElse(null)))),
					null
			)
	);

	private final MinecraftServer server;
	private @Nullable BlockPos portal;
	private Phase phase;
	private long phaseStart;
	/** When the gathering runs out. */
	private long phaseEnd;
	/** How many of the frame's slots have had their eye go in. */
	private int revealed;
	/** Bit per slot: the ones the event put an eye in, which are emptied again when it is reset. */
	private int filled;
	private @Nullable Shaft.State shaftState;
	private @Nullable Shaft shaft;

	// Not saved: what is shown and who is told, all worked out again from the above.
	private final Herald herald;
	private final Atmosphere atmosphere = new Atmosphere();
	private final Glide glide = new Glide();
	private @Nullable Spectacle spectacle;
	/** The slots in the order the eyes go in, worked out from the room once. */
	private int @Nullable [] order;
	private @Nullable PortalWaypoint waypoint;
	/** Who asked for the shaft, told when it is carved. */
	private @Nullable CommandSourceStack shaftReporter;

	private EndOpeningData(MinecraftServer server, @Nullable BlockPos portal, Phase phase, long phaseStart, long phaseEnd, int revealed, int filled, @Nullable Shaft.State shaftState) {
		this.server = server;
		this.herald = new Herald(server);
		this.portal = portal;
		this.phase = phase;
		this.phaseStart = phaseStart;
		this.phaseEnd = phaseEnd;
		this.revealed = revealed;
		this.filled = filled;
		setShaft(shaftState);
	}

	public @Nullable BlockPos getPortal() {
		return portal;
	}

	public Phase getPhase() {
		return phase;
	}

	public boolean isRunning() {
		return phase == Phase.GATHERING || phase == Phase.ANIMATING;
	}

	/** Whether the portal is lit, during the event or after it. */
	public boolean isOpen() {
		return phase == Phase.LIT || phase == Phase.DONE;
	}

	/** How much of the shaft is carved, 0 to 100. */
	public int carvedPercent() {
		return shaftState == null ? 0 : shaftState.progress() * 100 / Shaft.steps();
	}

	public boolean isJoinAllowed() {
		return server.overworld().getGameRules().get(EndOpeningRules.ALLOW_JOIN);
	}

	/** Whether someone is at the portal: anywhere round the shaft from just under the chamber floor up. */
	public boolean isAtPortal(ServerPlayer player) {
		if (portal == null || shaftState == null || player.level() != server.overworld()) return false;
		double dx = player.getX() - portal.getX() - 0.5, dz = player.getZ() - portal.getZ() - 0.5;
		return dx * dx + dz * dz <= GATHER_RADIUS * GATHER_RADIUS && player.getY() >= shaftState.floor() - 4;
	}

	/**
	 * Carves the shaft down to a portal room and locks the End. A shaft already carved is put back first, so this also
	 * re-rolls one; the backup taken before the first carving at a portal is kept for every re-roll there. False if an event
	 * is running.
	 */
	public boolean prepare(BlockPos centre, BoundingBox room, long seed, @Nullable CommandSourceStack reporter) {
		if (isRunning()) return false;
		reset();
		boolean reroll = shaftState != null && shaftState.portal().equals(centre);
		if (shaftState != null) Excavation.restore(server, shaftState);
		portal = centre;
		order = null;
		setShaft(Excavation.begin(server, centre, room, seed, !reroll));
		frame().emptyAll();
		shaftReporter = reporter;
		phase = Phase.PREPARING;
		lockEnd();
		setDirty();
		return true;
	}

	/** Puts the ground back as it was before the shaft and forgets the portal. False if an event is running. */
	public boolean unprepare() {
		if (isRunning()) return false;
		reset();
		if (shaftState != null) Excavation.restore(server, shaftState);
		setShaft(null);
		portal = null;
		order = null;
		phase = Phase.NONE;
		setDirty();
		return true;
	}

	private void setShaft(@Nullable Shaft.State state) {
		shaftState = state;
		shaft = state == null ? null : new Shaft(state);
	}

	/** Resets whatever event came before and starts gathering at the prepared frame. False if there is no carved shaft. */
	public boolean start(long gatherTicks) {
		if (shaftState == null || !shaftState.isCarved() || isRunning()) return false;
		reset();
		phase = Phase.GATHERING;
		phaseStart = now();
		phaseEnd = phaseStart + gatherTicks;
		lockEnd();
		setDirty();
		herald.started(gatherTicks);
		return true;
	}

	/** Moves the end of a running countdown to {@code ticks} from now, sooner or later. False unless it is counting down. */
	public boolean reschedule(long ticks) {
		if (phase != Phase.GATHERING) return false;
		phaseEnd = now() + ticks;
		setDirty();
		herald.rescheduled(ticks);
		return true;
	}

	/** Puts everything the event changed at the frame back and leaves the End locked. The shaft stays. */
	public void reset() {
		boolean wasOpen = isOpen();
		if (portal != null && phase != Phase.PREPARING && phase != Phase.PREPARED) {
			var frame = frame();
			frame.load();
			if (phase == Phase.LIT || phase == Phase.DONE) frame.setPortal(false);
			for (int i = 0; i < PortalFrame.SLOTS; i++) {
				if ((filled & (1 << i)) != 0) frame.empty(i);
			}
			frame.setForced(false);
		}
		herald.hideBar();
		if (phase != Phase.NONE) lockEnd();
		revealed = 0;
		filled = 0;
		if (shaftState == null) {
			portal = null;
			phase = Phase.NONE;
		} else {
			phase = shaftState.isCarved() ? Phase.PREPARED : Phase.PREPARING;
		}
		setDirty();
		if (wasOpen) refreshCommands();
	}

	/** Moves on to the next phase now. */
	public boolean skip() {
		switch (phase) {
			case GATHERING -> beginAnimation();
			case ANIMATING -> {
				while (revealed < PortalFrame.SLOTS) reveal(revealed++);
				lightPortal();
			}
			case LIT -> finish();
			default -> {
				return false;
			}
		}
		return true;
	}

	/** The event ends with the first dragon killed after the portal lights. */
	public void onDragonKilled() {
		if (phase == Phase.LIT) {
			finish();
			herald.dragonFallen();
		}
	}

	/** Where someone joining late can be put, or null if the portal isn't lit or there's nowhere safe. */
	public @Nullable Arrival arrivalSpot() {
		return isOpen() && shaftState != null ? Arrival.find(server.overworld(), shaftState) : null;
	}

	/** Whether to offer someone the way to join: once the portal is lit, if they are neither there nor in the End. */
	boolean mayJoin(ServerPlayer player) {
		return isOpen() && isJoinAllowed() && !isAtPortal(player) && player.level().dimension() != Level.END;
	}

	/** Sends everyone their commands again, so joining shows up in or disappears from their suggestions. */
	private void refreshCommands() {
		for (var player : server.getPlayerList().getPlayers()) {
			server.getCommands().sendCommands(player);
		}
	}

	public void tick() {
		long now = now();
		switch (phase) {
			case PREPARING -> tickCarving();
			case GATHERING -> {
				if (now >= phaseEnd) {
					beginAnimation();
				} else if (now % 10 == 0) {
					herald.countdown(phaseEnd - now, (float) (phaseEnd - now) / (phaseEnd - phaseStart));
					herald.gathered(portal, gathered());
				}
			}
			case ANIMATING -> tickAnimation(now);
			default -> {
			}
		}
		if (shaft != null && shaftState.isCarved()) glide.tick(server.overworld(), shaft, now);
		tickSky(now);
		atmosphere.tick(server, now, portal, night(now), tint(now), flash(now));
		tickWaypoint();
	}

	private void tickCarving() {
		if (shaft == null) return;
		shaftState = Excavation.carve(server, shaft, shaftState);
		setDirty();
		if (!shaftState.isCarved()) return;
		phase = Phase.PREPARED;
		var message = Component.literal("The shaft at " + shaftState.portal().toShortString() + " is carved (seed " + shaftState.seed() + "). Re-roll it with /end-opening prepare again, or start the event.");
		LOGGER.info(message.getString());
		if (shaftReporter != null) {
			shaftReporter.sendSuccess(() -> message, true);
			shaftReporter = null;
		}
	}

	private void beginAnimation() {
		phase = Phase.ANIMATING;
		phaseStart = now();
		revealed = 0;
		frame().setForced(true);
		setDirty();
		server.overworld().playSound(null, portal, SoundEvents.BEACON_ACTIVATE, SoundSource.MASTER, 20f, 0.6f);
		herald.timeUp();
	}

	/** An eye goes in when it lands, which is when the spectacle's flight for it ends. */
	private void tickAnimation(long now) {
		var frame = frame();
		if (!frame.isLoaded()) return;
		long elapsed = now - phaseStart;
		for (int due = Eyes.landed(elapsed); revealed < due; ) {
			reveal(revealed++);
			setDirty();
		}
		if (now % 10 == 0) herald.lighting(revealed);
		if (revealed == PortalFrame.SLOTS) Finale.tick(server.overworld(), portal, elapsed);
		// The world goes dark and silent as the last eye goes in, and the portal lights in a flash.
		if (revealed == PortalFrame.SLOTS && elapsed >= Eyes.ALL_IN + Finale.STRIKE) lightPortal();
	}

	/** The {@code nth} eye goes in, its sound the frame's own and a touch higher than the one before, building to the ignition. */
	private void reveal(int nth) {
		var frame = frame();
		int slot = order()[nth];
		if (frame.fill(slot)) {
			filled |= 1 << slot;
			float pitch = 1 + 0.15f * nth / (PortalFrame.SLOTS - 1);
			server.overworld().playSound(null, frame.slot(slot), SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 2f, pitch);
			landing(Vec3.atLowerCornerOf(frame.slot(slot)).add(0.5, 14.5 / 16, 0.5));
		}
	}

	/** Where an eye lands: a soft burst, a short flare of light rising from the slot, and a ring rippling out across the frame. */
	private void landing(Vec3 at) {
		var level = server.overworld();
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, 16, 0.15, 0.05, 0.15, 0.06);
		for (int i = 0; i < 6; i++) {
			// With a count of 0 the offset is the particle's motion instead of a spread: straight up, the first fastest.
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 0.1, at.z, 0, 0, 1, 0, 0.12 + 0.05 * i);
		}
		for (int i = 0; i < 16; i++) {
			double angle = Math.PI * 2 * i / 16;
			level.sendParticles(ParticleTypes.WITCH, at.x, at.y + 0.05, at.z, 0, Math.cos(angle), 0, Math.sin(angle), 0.18);
		}
	}

	private void lightPortal() {
		var frame = frame();
		frame.setPortal(true);
		frame.setForced(false);
		var settings = PortalBlockerSettings.getInstance(server);
		for (var type : PortalState.BlockingType.values()) {
			settings.setPortalBlockedGlobally(PortalTypeRegistry.END, type, false);
		}
		phase = Phase.LIT;
		phaseStart = now();
		setDirty();
		var level = server.overworld();
		Finale.lift(server);
		Finale.boom(level, portal);
		level.playSound(null, portal, SoundEvents.END_PORTAL_SPAWN, SoundSource.MASTER, 30f, 1f);
		level.playSound(null, portal, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.MASTER, 20f, 0.5f);
		herald.lit(this::mayJoin);
		refreshCommands();
	}

	/** The event is over: the sky collapses into the shaft and the End is left as it is. */
	private void finish() {
		phase = Phase.DONE;
		phaseStart = now();
		setDirty();
	}

	/** The End is closed for travel, generation and opening other portals until the event opens it. */
	private void lockEnd() {
		var settings = PortalBlockerSettings.getInstance(server);
		for (var type : PortalState.BlockingType.values()) {
			settings.setPortalBlockedGlobally(PortalTypeRegistry.END, type, true);
		}
	}

	/** How much night the event shows the players near it: coming on as gathering starts, fading once it is over. */
	private float night(long now) {
		return switch (phase) {
			case GATHERING -> Math.min(1, (now - phaseStart) / NIGHT_TRANSITION);
			case ANIMATING, LIT -> 1;
			case DONE -> Math.max(0, 1 - (now - phaseStart) / NIGHT_TRANSITION);
			default -> 0;
		};
	}

	/** How strong the violet tint is: deepening as the countdown runs out, gone the moment the portal lights. */
	private float tint(long now) {
		return switch (phase) {
			case GATHERING -> 0.3f + 0.7f * countdown(now) * night(now);
			case ANIMATING -> 1;
			default -> 0;
		};
	}

	/** How white those screens are: a flash as the portal lights, then fading. */
	private float flash(long now) {
		return phase == Phase.LIT ? Finale.flash(now - phaseStart) : 0;
	}

	/** How far the countdown has got, 0 to 1. */
	private float countdown(long now) {
		// Clamped, since moving the end later can leave more to go than the countdown started with.
		return Math.clamp(1f - (float) (phaseEnd - now) / Math.max(1, phaseEnd - phaseStart), 0f, 1f);
	}

	private void tickSky(long now) {
		var state = shaftState;
		boolean shown = state != null && state.isCarved() && (phase == Phase.GATHERING || phase == Phase.ANIMATING || phase == Phase.LIT);
		if (!shown) {
			if (spectacle != null) {
				spectacle.collapse();
				spectacle = null;
			}
			return;
		}
		// The attachment goes with its chunk when that unloads, so it is put back once the chunk is loaded again.
		if (spectacle != null && spectacle.getAttachment() == null) spectacle = null;
		if (spectacle == null) {
			var at = new Vec3(state.portal().getX() + 0.5, state.rimY() + 1, state.portal().getZ() + 0.5);
			if (!server.overworld().hasChunkAt(BlockPos.containing(at))) return;
			spectacle = createSpectacle(at);
			ChunkAttachment.ofTicking(spectacle, server.overworld(), at);
		}
		switch (phase) {
			case GATHERING -> spectacle.setGathering(countdown(now));
			case ANIMATING -> spectacle.setAnimating(now - phaseStart);
			case LIT -> spectacle.setLit(now - phaseStart);
			default -> {
			}
		}
	}

	/** The spectacle attached at {@code at}, told where each eye's slot is from there. */
	private Spectacle createSpectacle(Vec3 at) {
		var frame = frame();
		var slots = new ArrayList<Vector3f>();
		var facings = new ArrayList<Direction>();
		for (int i = 0; i < PortalFrame.SLOTS; i++) {
			var slot = frame.slot(i);
			slots.add(new Vector3f((float) (slot.getX() + 0.5 - at.x), (float) (slot.getY() + 14.5 / 16 - at.y), (float) (slot.getZ() + 0.5 - at.z)));
			facings.add(frame.facingOf(i));
		}
		var middle = new Vector3f((float) (portal.getX() + 0.5 - at.x), (float) (portal.getY() - at.y), (float) (portal.getZ() + 0.5 - at.z));
		return new Spectacle(slots, facings, middle, order());
	}

	/** The eye on everyone's locator bar, pointing at the frame, from the start of gathering until the event is over. */
	private void tickWaypoint() {
		boolean wanted = portal != null && (phase == Phase.GATHERING || phase == Phase.ANIMATING || phase == Phase.LIT);
		var manager = server.overworld().getWaypointManager();
		if (wanted && waypoint == null) {
			waypoint = new PortalWaypoint(portal);
			manager.trackWaypoint(waypoint);
		} else if (!wanted && waypoint != null) {
			manager.untrackWaypoint(waypoint);
			waypoint = null;
		}
	}

	private int gathered() {
		return (int) server.overworld().players().stream().filter(player -> !player.isSpectator() && isAtPortal(player)).count();
	}

	private int[] order() {
		if (order == null) {
			var frame = frame();
			order = frame.chaseOrder();
			LOGGER.info("The portal room's steps come up on the {} side of the frame; the eyes go in from the far side to the near one", frame.stairsSide().getSerializedName());
		}
		return order;
	}

	private PortalFrame frame() {
		return new PortalFrame(server.overworld(), portal);
	}

	private long now() {
		return server.overworld().getGameTime();
	}
}
