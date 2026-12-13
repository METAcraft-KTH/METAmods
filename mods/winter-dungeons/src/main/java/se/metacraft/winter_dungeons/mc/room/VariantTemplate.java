package se.metacraft.winter_dungeons.mc.room;

import com.mojang.datafixers.DataFixer;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.geometry.BoxSize;
import se.metacraft.winter_dungeons.mc.mixin.StructureTemplateAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A build saved as a vanilla structure template (all blocks, air too, with block entities and decoration entities),
 * read back in a form that can be placed bit by bit.
 */
public final class VariantTemplate implements AreaBuild.Content {
	private final StructureTemplate template;
	private final BoxSize size;
	private final BlockState[] states;
	private final Map<Integer, CompoundTag> blockEntities = new HashMap<>();

	private VariantTemplate(StructureTemplate template) {
		this.template = template;
		Vec3i size = template.getSize();
		this.size = new BoxSize(size.getX(), size.getY(), size.getZ());
		this.states = new BlockState[size.getX() * size.getY() * size.getZ()];
		Arrays.fill(states, Blocks.AIR.defaultBlockState());
		List<StructureTemplate.Palette> palettes = ((StructureTemplateAccessor) template).dungeons$palettes();
		if (palettes.isEmpty()) {
			return;
		}
		for (StructureTemplate.StructureBlockInfo info : palettes.getFirst().blocks()) {
			int index = index(info.pos().getX(), info.pos().getY(), info.pos().getZ());
			states[index] = info.state();
			if (info.nbt() != null) {
				blockEntities.put(index, info.nbt());
			}
		}
	}

	/** Takes the box's blocks and decoration from the world (all loaded) and writes them to the file. */
	public static void save(ServerLevel level, BlockBox box, Path file) throws IOException {
		StructureTemplate template = new StructureTemplate();
		BlockPos origin = new BlockPos(box.minX(), box.minY(), box.minZ());
		BoxSize size = box.size();
		template.fillFromWorld(level, origin, new Vec3i(size.x(), size.y(), size.z()), false, List.of());
		AABB area = AABB.encapsulatingFullBlocks(origin, new BlockPos(box.maxX(), box.maxY(), box.maxZ()));
		for (Entity entity : level.getEntities((Entity) null, area,
				e -> AreaBuild.isIn(box, e) && AreaBuild.isDecoration(e))) {
			TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
			if (entity.save(output)) {
				Vec3 at = entity.position().subtract(Vec3.atLowerCornerOf(origin));
				((StructureTemplateAccessor) template).dungeons$entities().add(new StructureTemplate.StructureEntityInfo(
						at, BlockPos.containing(at), output.buildResult()));
			}
		}
		Files.createDirectories(file.getParent());
		Path temp = file.resolveSibling(file.getFileName() + ".tmp");
		NbtIo.writeCompressed(NbtUtils.addCurrentDataVersion(template.save(new CompoundTag())), temp);
		Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	/** Reads a saved template; may be called off the server thread. */
	public static VariantTemplate load(Path file, DataFixer fixer) throws IOException {
		return load(Files.readAllBytes(file), fixer);
	}

	/** Reads a gzipped template, e.g. one that comes with the mod. */
	public static VariantTemplate load(byte[] bytes, DataFixer fixer) throws IOException {
		CompoundTag saved = NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtAccounter.unlimitedHeap());
		StructureTemplate template = new StructureTemplate();
		template.load(BuiltInRegistries.BLOCK,
				DataFixTypes.STRUCTURE.updateToCurrentVersion(fixer, saved, NbtUtils.getDataVersion(saved, 500)));
		return new VariantTemplate(template);
	}

	public BoxSize size() {
		return size;
	}

	@Override
	public BlockState state(int x, int y, int z) {
		return states[index(x, y, z)];
	}

	@Override
	public Optional<CompoundTag> blockEntity(int x, int y, int z) {
		return Optional.ofNullable(blockEntities.get(index(x, y, z)));
	}

	@Override
	public void placeEntities(ServerLevel level, BlockPos origin) {
		((StructureTemplateAccessor) template).dungeons$placeEntities(level, origin, Mirror.NONE, Rotation.NONE,
				BlockPos.ZERO, BoundingBox.infinite(), false, ProblemReporter.DISCARDING);
	}

	/**
	 * Its entities, turned as the blocks are by {@link se.metacraft.winter_dungeons.core.geometry.Turn}.
	 *
	 * @param corner where its lowest corner is once turned
	 */
	public void placeEntities(ServerLevel level, BlockPos corner, Rotation rotation) {
		int sx = size.x() - 1;
		int sz = size.z() - 1;
		// Vanilla turns round the origin; this keeps the lowest corner where it is.
		BlockPos origin = switch (rotation) {
			case CLOCKWISE_90 -> corner.offset(sz, 0, 0);
			case CLOCKWISE_180 -> corner.offset(sx, 0, sz);
			case COUNTERCLOCKWISE_90 -> corner.offset(0, 0, sx);
			case NONE -> corner;
		};
		((StructureTemplateAccessor) template).dungeons$placeEntities(level, origin, Mirror.NONE, rotation, BlockPos.ZERO,
				BoundingBox.infinite(), false, ProblemReporter.DISCARDING);
	}

	private int index(int x, int y, int z) {
		return (y * size.z() + z) * size.x() + x;
	}
}
