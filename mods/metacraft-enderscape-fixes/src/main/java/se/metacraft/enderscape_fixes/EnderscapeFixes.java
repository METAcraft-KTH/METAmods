package se.metacraft.enderscape_fixes;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import se.metacraft.enderscape_fixes.compat.EnderscapeCompat;
import se.metacraft.enderscape_fixes.compat.ResourcePacks;
import se.metacraft.lib.METAcraftLib;
import se.metacraft.lib.compat.IsLoaded;

import java.util.Optional;

public class EnderscapeFixes implements ModInitializer {

	public static final String NAMESPACE = METAcraftLib.NAMESPACE;
	public static final String MODID = "metacraft-enderscape-fixes";
	public static final Logger LOGGER = LogManager.getLogger(MODID);

	public static boolean enderscape() {
		return FabricLoader.getInstance().isModLoaded("enderscape");
	}

	public static boolean enderscapePolymer() {
		return FabricLoader.getInstance().isModLoaded("enderscape-polymer-patch");
	}

	@Override
	public void onInitialize() {
		if (enderscapePolymer() && IsLoaded.RESOURCE_PACKS.isLoaded()) {
			ResourcePacks.addEnderscapeSource();
		}
	}

	public static boolean isSound(String path) {
		return path.startsWith("assets/enderscape/sounds/");
	}

	public static Identifier getID(String id) {
		return Identifier.fromNamespaceAndPath(NAMESPACE, id);
	}

	public static Optional<Identifier> getStrongholdID() {
		if (enderscape()) {
			return Optional.of(EnderscapeCompat.getStrongholdID());
		}
		return Optional.empty();
	}
}
