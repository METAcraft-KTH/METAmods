package se.metacraft.enderscape_fixes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import eu.pb4.enderscapepatch.impl.res.ResourcePackGenerator;
import eu.pb4.polymer.resourcepack.api.ResourcePackBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import java.io.IOException;
import java.nio.file.Files;

@Pseudo
@Mixin(ResourcePackGenerator.class)
public class ResourcePackGeneratorMixin {

	@WrapOperation(
		method = "build",
		at = {
			@At(
				value = "INVOKE",
				target = "Leu/pb4/polymer/resourcepack/api/ResourcePackBuilder;getData(Ljava/lang/String;)[B"
			),
			@At(
				value = "INVOKE",
				target = "Leu/pb4/polymer/resourcepack/api/ResourcePackBuilder;getDataOrSource(Ljava/lang/String;)[B"
			)
		}
	)
	private static byte[] getData(ResourcePackBuilder instance, String s, Operation<byte[]> original) {
		var resource = original.call(instance, s);
		if (resource == null) {
			var container = FabricLoader.getInstance().getModContainer("enderscape").orElseThrow();
			return container.findPath(s).map(
				path -> {
					try {
						return Files.readAllBytes(path);
					} catch (IOException e) {
						throw new RuntimeException(e);
					}
				}
			).orElse(null);
		}
		return resource;
	}

}
