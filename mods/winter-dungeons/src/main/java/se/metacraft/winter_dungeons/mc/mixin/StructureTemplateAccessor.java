package se.metacraft.winter_dungeons.mc.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** A template's contents, which vanilla only places all at once. */
@Mixin(StructureTemplate.class)
public interface StructureTemplateAccessor {
	@Accessor("palettes")
	List<StructureTemplate.Palette> dungeons$palettes();

	@Accessor("entityInfoList")
	List<StructureTemplate.StructureEntityInfo> dungeons$entities();

	@Accessor("size")
	void dungeons$setSize(Vec3i size);

	@Invoker("placeEntities")
	void dungeons$placeEntities(ServerLevelAccessor level, BlockPos origin, Mirror mirror, Rotation rotation,
			BlockPos pivot, BoundingBox bounds, boolean finalizeMobs, ProblemReporter problems);
}
