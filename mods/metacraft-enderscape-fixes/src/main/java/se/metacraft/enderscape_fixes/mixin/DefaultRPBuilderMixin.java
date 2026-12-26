package se.metacraft.enderscape_fixes.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import eu.pb4.polymer.resourcepack.impl.generation.DefaultRPBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import se.metacraft.enderscape_fixes.EnderscapeFixes;
import se.metacraft.lib.compat.IsLoaded;

import java.nio.file.Path;

@Pseudo
@Mixin(DefaultRPBuilder.class)
public class DefaultRPBuilderMixin {

	@Inject(
		method = "lambda$copyAssets$1",
		at = @At(
			value = "INVOKE",
			target = "Ljava/nio/file/Files;isRegularFile(Ljava/nio/file/Path;[Ljava/nio/file/LinkOption;)Z"
		),
		cancellable = true
	)
	public void skipSounds(Path assets, String x, Path file, CallbackInfo ci, @Local(name = "path") String path) {
		if (IsLoaded.RESOURCE_PACKS.isLoaded() && EnderscapeFixes.isSound(x + "/" + path)) {
			ci.cancel();
		}
	}

}
