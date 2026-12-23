package se.metacraft.faster_happy_ghasts;

import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import se.metacraft.lib.METAcraftLib;

public class FasterHappyGhasts implements ModInitializer {
	public static final String MODID = "metacraft-faster-happy-ghasts";

	@Override
	public void onInitialize() {
	}

	public static Identifier getID(String path) {
		return Identifier.fromNamespaceAndPath(METAcraftLib.NAMESPACE, path);
	}
}
