package se.metacraft.cutscenes.compat;

import ca.spottedleaf.starlight.common.light.vanillainterface.ThreadedLevelLightEngineVanillaInterface;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.LevelLightEngine;

public class ScalableLux {

	public static LayerLightEventListener getSkyListener(LevelLightEngine storage) {
		if (storage instanceof ThreadedLevelLightEngineVanillaInterface iface) {
			return iface.scalablelux$getLightEngine().getSkyReader();
		}
		System.out.println("Test");
		return null;
	}

	public static LayerLightEventListener getBlockListener(LevelLightEngine storage) {
		if (storage instanceof ThreadedLevelLightEngineVanillaInterface iface) {
			return iface.scalablelux$getLightEngine().getBlockReader();
		}
		return null;
	}

}
