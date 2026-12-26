package se.metacraft.winter_dungeons.mc.room;

import se.metacraft.winter_dungeons.core.board.BoardSign;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.run.RunMobTag;
import se.metacraft.winter_dungeons.core.run.Runs;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.run.RunJournalData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Overwrites a box of the world, spread over ticks (SPEC.md section 16): its chunks are kept loaded meanwhile, nothing
 * drops and no neighbour updates, so everything stands exactly as given. What Runs left lying in the box goes. Not
 * journalled: the box is overwritten again before the next Run.
 */
public final class AreaBuild {
	/** Entities that are part of a build: saved with a Variant, and replaced with the blocks. */
	private static final Set<EntityType<?>> DECORATION = Set.of(EntityTypes.ITEM_FRAME, EntityTypes.GLOW_ITEM_FRAME,
			EntityTypes.PAINTING, EntityTypes.ARMOR_STAND, EntityTypes.MANNEQUIN, EntityTypes.BLOCK_DISPLAY,
			EntityTypes.ITEM_DISPLAY, EntityTypes.TEXT_DISPLAY, EntityTypes.INTERACTION, EntityTypes.MARKER,
			// The maze's rooms have cushions: the old ones must go before the new pieces bring theirs.
			EntityTypes.CUSHION);
	private static final int TICKET_TICKS = 20;
	private static final int BLOCKS_PER_CHECK = 64;

	/** What to build; positions count from the box's lowest corner. */
	public interface Content {
		BlockState state(int x, int y, int z);

		/** The block entity's data, if it has any. */
		default Optional<CompoundTag> blockEntity(int x, int y, int z) {
			return Optional.empty();
		}

		/** Once all blocks stand. */
		default void placeEntities(ServerLevel level, BlockPos origin) {
		}

		/** Whether the block there stays as it is in the world (e.g. what is round the globe). */
		default boolean keeps(int x, int y, int z) {
			return false;
		}
	}

	private final BlockBox box;
	private final Content content;
	/** Boxes inside it that are left alone. */
	private final List<BlockBox> kept;
	private final List<ChunkPos> chunks;
	private int ticks;
	private boolean started;
	/** Progress: which chunk, and which of its blocks inside the box. */
	private int chunk;
	private int block;
	private int changed;

	public AreaBuild(BlockBox box, Content content) {
		this(box, content, List.of());
	}

	/** @param kept where everything stays as it is: blocks, entities and what they are about to do */
	public AreaBuild(BlockBox box, Content content, List<BlockBox> kept) {
		this.box = box;
		this.content = content;
		this.kept = List.copyOf(kept);
		this.chunks = chunksOf(box);
	}

	/** Every chunk the box touches. */
	public static List<ChunkPos> chunksOf(BlockBox box) {
		List<ChunkPos> chunks = new ArrayList<>();
		for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
			for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
				chunks.add(new ChunkPos(x, z));
			}
		}
		return chunks;
	}

	/** Whether blocks and entities of all the box's chunks are there. */
	public static boolean isLoaded(ServerLevel level, BlockBox box) {
		return areLoaded(level, chunksOf(box));
	}

	private static boolean areLoaded(ServerLevel level, List<ChunkPos> chunks) {
		return chunks.stream().allMatch(at -> level.getChunkSource().getChunkNow(at.x(), at.z()) != null
				&& level.areEntitiesLoaded(at.pack()));
	}

	/** How many blocks were different. */
	public int changed() {
		return changed;
	}

	/** Does as much as the budget allows; call once per tick until it returns true: finished. */
	public boolean step(ServerLevel level, WorkBudget budget) {
		if (ticks++ % TICKET_TICKS == 0) {
			chunks.forEach(at -> level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, at, 1));
		}
		if (!areLoaded(level, chunks)) {
			return false;
		}
		if (!started) {
			started = true;
			clear(level);
		}
		while (chunk < chunks.size()) {
			if (!step(level, chunks.get(chunk), budget)) {
				return false;
			}
			chunk++;
			block = 0;
		}
		clear(level);
		content.placeEntities(level, origin());
		return true;
	}

	/** Lowest layer first. Returns whether the chunk's part is finished. */
	private boolean step(ServerLevel level, ChunkPos at, WorkBudget budget) {
		int minX = Math.max(box.minX(), at.getMinBlockX());
		int minZ = Math.max(box.minZ(), at.getMinBlockZ());
		int sizeX = Math.min(box.maxX(), at.getMaxBlockX()) - minX + 1;
		int sizeZ = Math.min(box.maxZ(), at.getMaxBlockZ()) - minZ + 1;
		int blocks = sizeX * sizeZ * (box.maxY() - box.minY() + 1);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (; block < blocks; block++) {
			if (block % BLOCKS_PER_CHECK == 0 && budget.isSpent()) {
				return false;
			}
			pos.set(minX + block % sizeX, box.minY() + block / (sizeX * sizeZ), minZ + block / sizeX % sizeZ);
			if (!level.isOutsideBuildHeight(pos) && !isKept(pos.getX(), pos.getY(), pos.getZ())) {
				set(level, pos, budget);
			}
		}
		return true;
	}

	private void set(ServerLevel level, BlockPos pos, WorkBudget budget) {
		replace(level, pos, content, origin(), () -> {
			budget.changedBlock();
			changed++;
		});
	}

	/**
	 * Makes one block what the content says.
	 *
	 * @param origin     where the content's lowest corner is
	 * @param beforehand done first if the block isn't already so
	 */
	public static void replace(ServerLevel level, BlockPos pos, Content content, BlockPos origin, Runnable beforehand) {
		int x = pos.getX() - origin.getX();
		int y = pos.getY() - origin.getY();
		int z = pos.getZ() - origin.getZ();
		if (content.keeps(x, y, z)) {
			return;
		}
		BlockState wanted = content.state(x, y, z);
		BlockState now = level.getBlockState(pos);
		boolean hasData = wanted.hasBlockEntity() || now.hasBlockEntity();
		if (now == wanted && !hasData) {
			return;
		}
		beforehand.run();
		if (hasData) {
			// A fresh block entity: nothing of the old one's data may stay.
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), RunJournalData.QUIET);
		}
		level.setBlock(pos, wanted, RunJournalData.QUIET);
		content.blockEntity(x, y, z).ifPresent(saved -> load(level, pos, saved));
	}

	/** Gives the block entity there its saved data. */
	static void load(ServerLevel level, BlockPos pos, CompoundTag saved) {
		BlockEntity entity = level.getBlockEntity(pos);
		if (entity == null) {
			return;
		}
		CompoundTag data = saved.copy();
		if (entity instanceof RandomizableContainer) {
			// Like vanilla templates: every paste rolls its own loot.
			data.putLong(RandomizableContainer.LOOT_TABLE_SEED_TAG, level.getRandom().nextLong());
		}
		entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
		entity.setChanged();
	}

	/** Leftovers of Runs, old decoration, drops, and block updates still waiting to happen. */
	private void clear(ServerLevel level) {
		BoundingBox bounds = new BoundingBox(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
		List<BlockBox> written = List.of(box);
		for (BlockBox left : kept) {
			written = written.stream().flatMap(part -> part.without(left).stream()).toList();
		}
		for (BlockBox part : written) {
			BoundingBox where = new BoundingBox(part.minX(), part.minY(), part.minZ(), part.maxX(), part.maxY(), part.maxZ());
			level.getBlockTicks().clearArea(where);
			level.getFluidTicks().clearArea(where);
		}
		for (Entity entity : level.getEntities((Entity) null, AABB.of(bounds), e -> isIn(box, e)
				&& !isKept(e.getX(), e.getY(), e.getZ()) && goes(e))) {
			entity.discard();
		}
	}

	private boolean isKept(double x, double y, double z) {
		return kept.stream().anyMatch(left -> left.contains(box.dimension(), x, y, z));
	}

	private static boolean goes(Entity entity) {
		Runs runs = DungeonsServer.get().runs();
		boolean run = RunMobTag.isRunEntity(entity.entityTags()) || entity.entityTags().contains(RunMobTag.MARK);
		if (run) {
			return RunMobTag.runOf(entity.entityTags()).filter(runs::isActive).isEmpty();
		}
		return isDecoration(entity) || entity instanceof ItemEntity || entity instanceof ExperienceOrb
				|| entity instanceof Projectile || entity instanceof AreaEffectCloud
				|| entity instanceof FallingBlockEntity || entity instanceof PrimedTnt;
	}

	/** Whether the entity belongs to what an admin built (not what the mod puts there). */
	public static boolean isDecoration(Entity entity) {
		return DECORATION.contains(entity.getType()) && BoardSign.dungeonOf(entity.entityTags()).isEmpty()
				&& !RunMobTag.isRunEntity(entity.entityTags());
	}

	public static boolean isIn(BlockBox box, Entity entity) {
		return box.contains(box.dimension(), entity.getX(), entity.getY(), entity.getZ());
	}

	private BlockPos origin() {
		return new BlockPos(box.minX(), box.minY(), box.minZ());
	}
}
