package se.metacraft.cutscenes.util.helper;

import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.BlockLightSectionStorage;
import net.minecraft.world.level.lighting.DataLayerStorageMap;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.lighting.SkyLightSectionStorage;
import se.metacraft.cutscenes.compat.ScalableLux;
import se.metacraft.cutscenes.mixin.LightEngineAccessor;
import se.metacraft.cutscenes.mixin.LevelLightEngineAccessor;
import se.metacraft.lib.compat.IsLoaded;

public class LightingHelper {

	public static LightEngine<?, SkyLightSectionStorage> getSkyLightProvider(LevelLightEngine provider) {
		return (LightEngine<?, SkyLightSectionStorage>) ((LevelLightEngineAccessor) provider).getSkyEngine();
	}

	public static LightEngine<? extends DataLayerStorageMap<?>, BlockLightSectionStorage> getBlockLightProvider(LevelLightEngine provider) {
		return (LightEngine<?, BlockLightSectionStorage>) ((LevelLightEngineAccessor) provider).getBlockEngine();
	}

	private static <S extends LayerLightSectionStorage<?>> S getLightStorage(LightEngine<?, S> provider) {
		return ((LightEngineAccessor<?, S>) provider).getStorage();
	}

	public static DataLayer getSkyLightDataLayer(LevelLightEngine provider, long pos) {
		if (IsLoaded.SCALABLELUX.isLoaded()) {
			var lux = ScalableLux.getSkyListener(provider).getDataLayerData(SectionPos.of(pos));
			if (lux != null) return lux;
		}
		var skyProvider = getSkyLightProvider(provider);
		return getLightStorage(skyProvider).getDataLayerData(pos);
	}

	public static DataLayer getBlockLightDataLayer(LevelLightEngine provider, long pos) {
		if (IsLoaded.SCALABLELUX.isLoaded()) {
			var lux = ScalableLux.getBlockListener(provider).getDataLayerData(SectionPos.of(pos));
			if (lux != null) return lux;
		}
		var skyProvider = getBlockLightProvider(provider);
		return getLightStorage(skyProvider).getDataLayerData(pos);
	}

}
