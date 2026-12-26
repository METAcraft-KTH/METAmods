package se.metacraft.endopening;

import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;

public class EndOpening implements ModInitializer {

	public static final String MODID = "end-opening";
	public static final String NAMESPACE = "end_opening";

	@Override
	public void onInitialize() {
		EndOpeningRules.init();
		Commands.init();
		ServerTickEvents.END_SERVER_TICK.register(server -> EndOpeningData.getInstance(server).tick());
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof EnderDragon && entity.level() instanceof ServerLevel level) {
				EndOpeningData.getInstance(level.getServer()).onDragonKilled();
			}
		});
		PolymerResourcePackUtils.addModAssets(MODID);
		PolymerResourcePackUtils.markAsRequired();
	}
}
