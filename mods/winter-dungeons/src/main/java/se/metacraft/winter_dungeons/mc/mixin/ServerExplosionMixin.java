package se.metacraft.winter_dungeons.mc.mixin;

import se.metacraft.winter_dungeons.mc.maze.Maze;
import se.metacraft.winter_dungeons.mc.rails.Rails;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/** Explosions (creepers, ...) leave the track and the maze of an active Run alone. */
@Mixin(ServerExplosion.class)
public abstract class ServerExplosionMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@Inject(method = "calculateExplodedPositions", at = @At("RETURN"), cancellable = true)
	private void dungeons$keepTrackAndMaze(CallbackInfoReturnable<List<BlockPos>> cir) {
		List<BlockPos> exploded = cir.getReturnValue();
		List<BlockPos> left = exploded.stream().filter(pos -> !Rails.isProtected(level, pos) && !Maze.isProtected(level, pos)).toList();
		if (left.size() < exploded.size()) {
			// A changeable list: the explosion shuffles it.
			cir.setReturnValue(new ArrayList<>(left));
		}
	}
}
