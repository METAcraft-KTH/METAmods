package se.metacraft.enderscape_fixes.mixin;

import eu.pb4.enderscapepatch.impl.EnderscapePolymerPatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(EnderscapePolymerPatch.class)
public class EnderscapePolymerPatchMixin {

	@Redirect(
		method = "onInitialize",
		at = @At(
			value = "INVOKE",
			target = "Leu/pb4/polymer/resourcepack/api/PolymerResourcePackUtils;addModAssets(Ljava/lang/String;)Z",
			ordinal = 0
		)
	)
	public boolean dontAddModAssets(String modId) {
		return false;
	}

}
