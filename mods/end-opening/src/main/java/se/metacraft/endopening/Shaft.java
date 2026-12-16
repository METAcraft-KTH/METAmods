package se.metacraft.endopening;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashSet;
import java.util.stream.IntStream;

/**
 * The chasm from the surface down to the portal room: a rough shaft that opens into a round chamber round the frame,
 * with a ledge path winding down its walls and the End bleeding into the rock further down. Everything is worked out
 * per block from the seed, so it can be carved a column at a time.
 */
public class Shaft {

	private static final double CHAMBER_RADIUS = 14;
	private static final int CHAMBER_HEIGHT = 20;
	private static final double SHAFT_RADIUS = 8;
	private static final double WALL_NOISE = 2.5;
	private static final double WALL_ROUGHNESS = 0.8;
	private static final int FLARE_DEPTH = 10;
	private static final double FLARE = 5;
	private static final double WANDER = 3;
	/** How far round the walls the rock is reworked: fluids and falling blocks sealed, the End let in. */
	private static final int SHELL = 3;
	/** How far round the walls fluids and falling blocks are sealed: further than the End reaches, past where the path is cut in. */
	private static final int SEAL = SHELL + 2;
	private static final double LEDGE_WIDTH = 3;
	/** Blocks of path per block of height. */
	private static final double LEDGE_STEP = 2.2;
	private static final double LEDGE_RISE = SHAFT_RADIUS / LEDGE_STEP;
	/** How far into the wall the path is cut where the wall leans over it. */
	private static final double HEADROOM_CUT = 2;
	/** How far out from the wall a tree's wood can be for the tree to be taken away with the shaft. */
	private static final double TREE_MARGIN = 4;
	/** Room left above the tallest surface for trees in the way. */
	private static final int CLEARANCE = 32;

	/** The furthest out from the frame a column can be changed. */
	public static final int REACH = (int) Math.ceil(SHAFT_RADIUS + WALL_NOISE + WALL_ROUGHNESS + FLARE + WANDER) + SEAL + 1;

	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	/**
	 * What is saved of a shaft: enough to work it out again, and how far carving has got. The ground's height in each column
	 * is measured before carving, since carving changes it.
	 */
	public record State(long seed, BlockPos portal, BoundingBox room, int floor, int rimY, int topY, int[] surfaces, int progress) {
		public static final Codec<State> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.LONG.fieldOf("seed").forGetter(State::seed),
				BlockPos.CODEC.fieldOf("portal").forGetter(State::portal),
				BoundingBox.CODEC.fieldOf("room").forGetter(State::room),
				Codec.INT.fieldOf("floor").forGetter(State::floor),
				Codec.INT.fieldOf("rim_y").forGetter(State::rimY),
				Codec.INT.fieldOf("top_y").forGetter(State::topY),
				Codec.INT_STREAM.xmap(IntStream::toArray, Arrays::stream).fieldOf("surfaces").forGetter(State::surfaces),
				Codec.INT.fieldOf("progress").forGetter(State::progress)
		).apply(instance, State::new));

		public State withProgress(int progress) {
			return new State(seed, portal, room, floor, rimY, topY, surfaces, progress);
		}

		public boolean isCarved() {
			return progress >= steps();
		}

		/** The lowest corner of everything carving can change, which is what the backup covers. */
		public BlockPos backupOrigin() {
			return new BlockPos(portal.getX() - REACH, floor - 3, portal.getZ() - REACH);
		}

		public Vec3i backupSize() {
			return new Vec3i(REACH * 2 + 1, topY - backupOrigin().getY() + 1, REACH * 2 + 1);
		}
	}

	public static int columns() {
		return (REACH * 2 + 1) * (REACH * 2 + 1);
	}

	/**
	 * Carving goes over every column twice. Fluid ticks keep running between batches, so water still next to an uncarved
	 * column can spill into a carved one; the second pass, with the walls sealed, clears that up.
	 */
	public static int steps() {
		return columns() * 2;
	}

	/**
	 * Where the chamber's floor is walked on: the portal room's own floor next to the frame (two below it in vanilla's
	 * room, one in Enderscape's), the lowest of the four sides.
	 */
	private static int measureFloor(ServerLevel level, BlockPos portal) {
		int floor = portal.getY();
		for (var side : Direction.Plane.HORIZONTAL) {
			var pos = portal.relative(side, 4).mutable();
			while (pos.getY() > portal.getY() - 4 && !level.getBlockState(pos.below()).isSolid()) {
				pos.move(0, -1, 0);
			}
			floor = Math.min(floor, pos.getY());
		}
		return floor;
	}

	private final State state;
	private final int floor;
	private final double startAngle;
	private final SimplexNoise wallNoise, roughNoise, wanderNoise, corruptNoise, kindNoise;

	public Shaft(State state) {
		this.state = state;
		this.floor = state.floor();
		var random = RandomSource.create(state.seed());
		wallNoise = new SimplexNoise(random);
		roughNoise = new SimplexNoise(random);
		wanderNoise = new SimplexNoise(random);
		corruptNoise = new SimplexNoise(random);
		kindNoise = new SimplexNoise(random);
		startAngle = random.nextDouble() * Mth.TWO_PI;
	}

	/** Measures the ground round the frame, before anything is carved. */
	public static State measure(ServerLevel level, long seed, BlockPos portal, BoundingBox room) {
		int rim = Integer.MIN_VALUE, top = Integer.MIN_VALUE;
		int side = REACH * 2 + 1;
		int[] surfaces = new int[columns()];
		for (int dx = -REACH; dx <= REACH; dx++) {
			for (int dz = -REACH; dz <= REACH; dz++) {
				int surface = surface(level, portal.getX() + dx, portal.getZ() + dz);
				surfaces[(dz + REACH) * side + dx + REACH] = surface;
				top = Math.max(top, surface);
				if (dx * dx + dz * dz <= SHAFT_RADIUS * SHAFT_RADIUS) {
					rim = Math.max(rim, surface);
				}
			}
		}
		return new State(seed, portal, room, measureFloor(level, portal), rim, Math.min(level.getMaxY(), top + CLEARANCE), surfaces, 0);
	}

	/**
	 * The top of the ground in a column, under any trees and plants. Water counts as ground: over the sea the shaft is walled
	 * up to the waterline, and the path goes up to it.
	 */
	private static int surface(ServerLevel level, int x, int z) {
		var pos = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
		while (pos.getY() > level.getMinY()) {
			var state = level.getBlockState(pos);
			if (!state.getFluidState().isEmpty() || !state.isAir() && !state.is(BlockTags.LOGS) && state.isSolid()) break;
			pos.move(0, -1, 0);
		}
		return pos.getY();
	}

	/** The column carving step this is on, counting through the square round the frame. */
	public BlockPos column(int step) {
		int side = REACH * 2 + 1;
		int index = step % columns();
		return new BlockPos(state.portal().getX() - REACH + index % side, 0, state.portal().getZ() - REACH + index / side);
	}

	public void carveColumn(ServerLevel level, int step) {
		var column = column(step);
		int x = column.getX(), z = column.getZ();
		int dx = x - state.portal().getX(), dz = z - state.portal().getZ();
		if (dx * dx + dz * dz > REACH * REACH) return;
		int surface = state.surfaces()[step % columns()];
		int top = Math.min(state.topY(), surface + CLEARANCE);
		var pos = new BlockPos.MutableBlockPos();
		for (int y = floor - 2; y <= top; y++) {
			pos.set(x, y, z);
			var old = level.getBlockState(pos);
			var now = decide(x, y, z, surface, old);
			if (now != old) {
				level.setBlock(pos, now, FLAGS);
			}
		}
	}

	private BlockState decide(int x, int y, int z, int surface, BlockState old) {
		if (inRoom(x, y, z)) {
			if (old.is(Blocks.SPAWNER)) return Blocks.AIR.defaultBlockState();
			// The room's corner lava would pour out once its walls are gone.
			if (old.getFluidState().is(FluidTags.LAVA) && (Math.abs(x - state.portal().getX()) > 1 || Math.abs(z - state.portal().getZ()) > 1)) {
				return Blocks.OBSIDIAN.defaultBlockState();
			}
			return old;
		}
		double dx = x + 0.5 - axisX(y), dz = z + 0.5 - axisZ(y);
		double rho = Math.sqrt(dx * dx + dz * dz);
		double theta = Math.atan2(dz, dx);
		double wall = wallRadius(theta, y, surface);
		if (y < floor) {
			if (rho >= wall) return rho < wall + SHELL ? shell(x, y, z, surface, old) : old;
			return y == floor - 1 || old.isAir() || isLoose(old) ? endMaterial(x, y, z, 1) : old;
		}
		if (rho < wall) {
			return isLedge(theta, rho, wall, y, surface) ? solid(x, y, z, surface, old) : Blocks.AIR.defaultBlockState();
		}
		if (rho < wall + HEADROOM_CUT && isHeadroom(theta, y, surface)) return Blocks.AIR.defaultBlockState();
		if (rho < wall + SHELL) return shell(x, y, z, surface, old);
		if (rho < wall + SEAL && isLoose(old)) return material(x, y, z);
		return old;
	}

	/** Inside the portal room, at or below the frame: the dais, the frame, the stairs and the lava under the portal are kept. */
	private boolean inRoom(int x, int y, int z) {
		var room = state.room();
		return x > room.minX() && x < room.maxX() && z > room.minZ() && z < room.maxZ() && y >= room.minY() && y <= state.portal().getY();
	}

	private double axisX(int y) {
		return state.portal().getX() + 0.5 + WANDER * wanderFade(y) * wanderNoise.get(y * 0.015, 0, 0);
	}

	private double axisZ(int y) {
		return state.portal().getZ() + 0.5 + WANDER * wanderFade(y) * wanderNoise.get(0, 0, y * 0.015 + 100);
	}

	/** The chamber stays centred on the frame, and the shaft above it is free to wander. */
	private double wanderFade(int y) {
		return Math.clamp((y - floor - CHAMBER_HEIGHT * 0.5) / 20.0, 0, 1);
	}

	private double wallRadius(double theta, int y, int surface) {
		double cos = Math.cos(theta), sin = Math.sin(theta);
		double radius = baseRadius(y);
		int belowSurface = surface - y;
		if (belowSurface < FLARE_DEPTH) {
			double t = 1 - Math.max(0, belowSurface) / (double) FLARE_DEPTH;
			radius += FLARE * t * t;
		}
		radius += WALL_NOISE * wallNoise.get(cos * 1.5, y * 0.08, sin * 1.5);
		radius += WALL_ROUGHNESS * roughNoise.get(cos * 4, y * 0.25, sin * 4);
		return radius;
	}

	/** A dome over the chamber, narrowing into the shaft. */
	private double baseRadius(int y) {
		int above = y - floor;
		if (above >= CHAMBER_HEIGHT) return SHAFT_RADIUS;
		double t = Math.max(0, above) / (double) CHAMBER_HEIGHT;
		return SHAFT_RADIUS + (CHAMBER_RADIUS - SHAFT_RADIUS) * (1 - t * t);
	}

	/**
	 * Whether this block is part of the ledge path: a spiral climbing one block every {@link #LEDGE_STEP} blocks, against the
	 * wall, thicker where it meets the rock so it reads as a shelf of the cliff.
	 */
	private boolean isLedge(double theta, double rho, double wall, int y, int surface) {
		double width = LEDGE_WIDTH + 0.7 * roughNoise.get(Math.cos(theta) * 3, y * 0.1 + 50, Math.sin(theta) * 3);
		double into = rho - (wall - width);
		if (into < 0) return false;
		int thickness = 1 + (int) (into * 1.3);
		int below = treadAbove(theta, y, surface);
		return below >= 1 && below <= thickness;
	}

	/** Whether this block is where someone on the ledge stands or has their head, cut into a wall that leans over the path. */
	private boolean isHeadroom(double theta, int y, int surface) {
		int below = treadAbove(theta, y, surface);
		return below >= -2 && below <= 0;
	}

	/** How far above this block the nearest of the path's treads at this angle is, or a large number if none is near. */
	private int treadAbove(double theta, int y, int surface) {
		double around = Mth.positiveModulo(theta - startAngle, Mth.TWO_PI);
		double loop = Mth.TWO_PI * LEDGE_RISE;
		int k0 = Mth.floor((y - floor) / loop - around / Mth.TWO_PI);
		int best = Integer.MAX_VALUE;
		for (int k = Math.max(0, k0 - 1); k <= k0 + 2; k++) {
			int tread = floor + Mth.floor((around + Mth.TWO_PI * k) * LEDGE_RISE);
			if (tread <= floor || tread > surface) continue;
			int above = tread - y;
			if (above >= -2 && Math.abs(above) < Math.abs(best)) best = above;
		}
		return best;
	}

	/** Rock round the void: sealed against fluids and falling blocks, and turned to the End where it has reached. */
	private BlockState shell(int x, int y, int z, int surface, BlockState old) {
		if (old.isAir()) return old;
		if (isLoose(old)) return material(x, y, z);
		if (y > surface) return old;
		double corruption = corruption(y);
		return isEnd(x, y, z, corruption) ? endMaterial(x, y, z, corruption) : old;
	}

	/** Something solid where the ledge goes: the rock that was there where there was rock, filled in where there was not. */
	private BlockState solid(int x, int y, int z, int surface, BlockState old) {
		if (old.isAir() || isLoose(old) || y > surface) return material(x, y, z);
		double corruption = corruption(y);
		return isEnd(x, y, z, corruption) ? endMaterial(x, y, z, corruption) : old;
	}

	private static boolean isLoose(BlockState state) {
		return !state.getFluidState().isEmpty() || state.getBlock() instanceof FallingBlock;
	}

	private BlockState material(int x, int y, int z) {
		double corruption = corruption(y);
		if (isEnd(x, y, z, corruption)) return endMaterial(x, y, z, corruption);
		return (y < 0 ? Blocks.DEEPSLATE : Blocks.STONE).defaultBlockState();
	}

	/** How far the End has got at this height: none near the surface, all of it at the chamber. */
	private double corruption(int y) {
		double depth = Math.clamp((state.rimY() - y) / (double) Math.max(1, state.rimY() - floor), 0, 1);
		double t = Math.clamp((depth - 0.2) / 0.75, 0, 1);
		return t * t * (3 - 2 * t);
	}

	private double veins(int x, int y, int z) {
		return corruptNoise.get(x * 0.09, y * 0.07, z * 0.09) * 0.5 + 0.5;
	}

	private boolean isEnd(int x, int y, int z, double corruption) {
		return veins(x, y, z) < corruption;
	}

	private BlockState endMaterial(int x, int y, int z, double corruption) {
		// A crust of obsidian where the End meets the rock.
		if (corruption - veins(x, y, z) < 0.05 && corruption < 1) return Blocks.OBSIDIAN.defaultBlockState();
		double kind = kindNoise.get(x * 0.15, y * 0.15, z * 0.15);
		if (corruption > 0.85 && kind > 0.35) return Blocks.CRYING_OBSIDIAN.defaultBlockState();
		if (kind > 0.1 + (1 - corruption) * 0.3) return Blocks.OBSIDIAN.defaultBlockState();
		return Blocks.END_STONE.defaultBlockState();
	}

	/**
	 * Takes away the trees on the rim once the shaft is carved, so none is left sliced in half: every tree with wood within a
	 * few blocks of the wall goes whole, and then any leaves no longer within a tree's reach of wood, as they would decay.
	 * Kept within the square carving covers, which is what the backup puts back.
	 */
	public void clearTrees(ServerLevel level) {
		int px = state.portal().getX(), pz = state.portal().getZ();
		int minY = Arrays.stream(state.surfaces()).min().orElse(floor), maxY = state.topY();
		var air = Blocks.AIR.defaultBlockState();
		var pos = new BlockPos.MutableBlockPos();
		// Every tree standing at the edge, found from its wood and followed along its branches.
		var wood = new HashSet<Long>();
		var queue = new ArrayDeque<Long>();
		int width = REACH * 2 + 1;
		for (int dx = -REACH; dx <= REACH; dx++) {
			for (int dz = -REACH; dz <= REACH; dz++) {
				int surface = state.surfaces()[(dz + REACH) * width + dx + REACH];
				for (int y = minY; y <= maxY; y++) {
					if (!isWood(level.getBlockState(pos.set(px + dx, y, pz + dz)))) continue;
					double rx = px + dx + 0.5 - axisX(y), rz = pz + dz + 0.5 - axisZ(y);
					if (Math.sqrt(rx * rx + rz * rz) < wallRadius(Math.atan2(rz, rx), y, surface) + TREE_MARGIN && wood.add(pos.asLong())) {
						queue.add(pos.asLong());
					}
				}
			}
		}
		while (!queue.isEmpty()) {
			var at = BlockPos.of(queue.poll());
			for (var next : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
				if (Math.abs(next.getX() - px) > REACH || Math.abs(next.getZ() - pz) > REACH) continue;
				if (isWood(level.getBlockState(next)) && wood.add(next.asLong())) queue.add(next.asLong());
			}
		}
		for (long at : wood) {
			level.setBlock(pos.set(at), air, FLAGS);
		}
		// Leaves within reach of the wood that is left stay, like in leaf decay; the rest, and vines, go.
		int leafReach = 6, outer = REACH + leafReach;
		var held = new HashSet<Long>();
		for (int dx = -outer; dx <= outer; dx++) {
			for (int dz = -outer; dz <= outer; dz++) {
				for (int y = minY; y <= maxY; y++) {
					if (isWood(level.getBlockState(pos.set(px + dx, y, pz + dz)))) {
						held.add(pos.asLong());
						queue.add(pos.asLong());
					}
				}
			}
		}
		for (int distance = 0; distance < leafReach && !queue.isEmpty(); distance++) {
			for (int count = queue.size(); count > 0; count--) {
				var at = BlockPos.of(queue.poll());
				for (var side : Direction.values()) {
					var next = at.relative(side);
					if (Math.abs(next.getX() - px) <= outer && Math.abs(next.getZ() - pz) <= outer
							&& level.getBlockState(next).is(BlockTags.LEAVES) && held.add(next.asLong())) {
						queue.add(next.asLong());
					}
				}
			}
		}
		for (int dx = -REACH; dx <= REACH; dx++) {
			for (int dz = -REACH; dz <= REACH; dz++) {
				for (int y = minY; y <= maxY; y++) {
					var old = level.getBlockState(pos.set(px + dx, y, pz + dz));
					boolean loose = old.is(BlockTags.LEAVES) && !old.getValue(LeavesBlock.PERSISTENT) && !held.contains(pos.asLong());
					if (loose || old.is(Blocks.VINE)) level.setBlock(pos, air, FLAGS);
				}
			}
		}
	}

	private static boolean isWood(BlockState state) {
		return state.is(BlockTags.LOGS) || state.is(Blocks.BEE_NEST);
	}

	/** Whether a position is in the shaft or the chamber, loosely: used for who is in it, not for carving. */
	public boolean contains(Vec3 position) {
		int y = Mth.floor(position.y);
		if (y < floor - 1 || y > state.rimY() + 4) return false;
		double reach = baseRadius(y) + WALL_NOISE + WALL_ROUGHNESS + (y > state.rimY() - FLARE_DEPTH ? FLARE : 0);
		double dx = position.x - axisX(y), dz = position.z - axisZ(y);
		return dx * dx + dz * dz <= reach * reach;
	}
}
