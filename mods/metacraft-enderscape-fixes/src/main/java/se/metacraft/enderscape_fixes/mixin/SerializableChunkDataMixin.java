package se.metacraft.enderscape_fixes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import se.metacraft.enderscape_fixes.EnderscapeFixes;

@Mixin(SerializableChunkData.class)
public class SerializableChunkDataMixin {

	@ModifyExpressionValue(
		method = {"unpackStructureStart", "lambda$unpackStructureReferences$0"},
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/resources/Identifier;tryParse(Ljava/lang/String;)Lnet/minecraft/resources/Identifier;"
		),
		require = 2
	)
	private static Identifier updateStrongholdReference(Identifier original) {
		if (BuiltinStructures.STRONGHOLD.identifier().equals(original)) {
			return EnderscapeFixes.getStrongholdID().orElse(original);
		}
		return original;
	}

}
