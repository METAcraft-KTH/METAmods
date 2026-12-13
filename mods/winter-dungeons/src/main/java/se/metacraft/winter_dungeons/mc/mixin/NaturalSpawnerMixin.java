package se.metacraft.winter_dungeons.mc.mixin;

import se.metacraft.winter_dungeons.mc.valley.ValleyMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * No mob spawns by itself in the Dungeon's own dimension (user, 2026-12-11; SPEC.md section 18): only the mod's
 * (Run mobs, minions, Krampus).
 */
@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerMixin {
	@Inject(method = "spawnForChunk", at = @At("HEAD"), cancellable = true)
	private static void dungeons$noSpawnsInTheValley(ServerLevel level, LevelChunk chunk, NaturalSpawner.SpawnState state,
			List<MobCategory> categories, CallbackInfo ci) {
		if (ValleyMap.isValley(level)) {
			ci.cancel();
		}
	}

	@Inject(method = "spawnMobsForChunkGeneration", at = @At("HEAD"), cancellable = true)
	private static void dungeons$noAnimalsInNewValleyChunks(ServerLevelAccessor level, BlockPos origin, ChunkPos chunk,
			RandomSource random, CallbackInfo ci) {
		if (ValleyMap.isValley(level.getLevel())) {
			ci.cancel();
		}
	}
}
