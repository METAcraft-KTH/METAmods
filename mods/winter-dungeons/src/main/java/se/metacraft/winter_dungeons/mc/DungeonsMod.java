package se.metacraft.winter_dungeons.mc;

import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import se.metacraft.winter_dungeons.mc.board.BoardSigns;
import se.metacraft.winter_dungeons.mc.board.DifficultyBoards;
import se.metacraft.winter_dungeons.mc.boss.ArenaEntrance;
import se.metacraft.winter_dungeons.mc.bridge.Bridge;
import se.metacraft.winter_dungeons.mc.castle.CastleGuards;
import se.metacraft.winter_dungeons.mc.command.DungeonCommands;
import se.metacraft.winter_dungeons.mc.command.Selector;
import se.metacraft.winter_dungeons.mc.command.ShowOutlines;
import se.metacraft.winter_dungeons.mc.item.DungeonItems;
import se.metacraft.winter_dungeons.mc.item.ToolAbilities;
import se.metacraft.winter_dungeons.mc.jigsaw.Jigsaws;
import se.metacraft.winter_dungeons.mc.loot.LootCeremony;
import se.metacraft.winter_dungeons.mc.maze.Maze;
import se.metacraft.winter_dungeons.mc.mob.DungeonMobs;
import se.metacraft.winter_dungeons.mc.model.DungeonModels;
import se.metacraft.winter_dungeons.mc.presents.Presents;
import se.metacraft.winter_dungeons.mc.queue.AllowedItemsTag;
import se.metacraft.winter_dungeons.mc.queue.Entrances;
import se.metacraft.winter_dungeons.mc.queue.QueueZones;
import se.metacraft.winter_dungeons.mc.rails.Rails;
import se.metacraft.winter_dungeons.mc.room.RoomController;
import se.metacraft.winter_dungeons.mc.run.Beds;
import se.metacraft.winter_dungeons.mc.run.RunController;
import se.metacraft.winter_dungeons.mc.run.RunEntities;
import se.metacraft.winter_dungeons.mc.run.RunItems;
import se.metacraft.winter_dungeons.mc.run.RunJournalData;
import se.metacraft.winter_dungeons.mc.run.RunMobs;
import se.metacraft.winter_dungeons.mc.run.RunScores;
import se.metacraft.winter_dungeons.mc.run.Spectating;
import se.metacraft.winter_dungeons.mc.run.StoryTeller;
import se.metacraft.winter_dungeons.mc.run.TabTimers;
import se.metacraft.winter_dungeons.mc.run.TriggerFiring;
import se.metacraft.winter_dungeons.mc.run.Visitors;
import se.metacraft.winter_dungeons.mc.sound.DungeonMusic;
import se.metacraft.winter_dungeons.mc.sound.Sounds;
import se.metacraft.winter_dungeons.mc.util.ResourcePack;
import se.metacraft.winter_dungeons.mc.valley.ValleyMap;
import se.metacraft.winter_dungeons.mc.valley.ValleyWeather;
import se.metacraft.winter_dungeons.mc.stats.StatsBoards;

/** Entry point: wires Fabric events to the Minecraft layer. Game rules live in {@code se.metacraft.winter_dungeons.core}. */
public final class DungeonsMod implements ModInitializer {
	public static final String MOD_ID = "winter-dungeons";
	/** Of the assets, data and saved state. Not the mod id: worlds made with the standalone mod keep working. */
	public static final String NAMESPACE = "dungeons";
	public static final Logger LOGGER = LoggerFactory.getLogger(NAMESPACE);

	@Override
	public void onInitialize() {
		PolymerResourcePackUtils.addModAssets(MOD_ID);
		PolymerResourcePackUtils.markAsRequired();
		DungeonItems.init();
		DungeonMobs.init();
		DungeonModels.init();
		CommandRegistrationCallback.EVENT.register(
				(dispatcher, buildContext, selection) -> DungeonCommands.register(dispatcher));
		ServerLifecycleEvents.SERVER_STARTING.register(ValleyMap::install);
		ServerLifecycleEvents.SERVER_STARTING.register(DungeonsServer::start);
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			ValleyMap.stopClock(server);
			AllowedItemsTag.logSize();
			Sounds.checkDefaults();
			RunJournalData journal = RunJournalData.get(server);
			journal.takeOverSmashedBlocks(server);
			journal.restoreAll(server);
			CastleGuards.warmUp(server);
		});
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> AllowedItemsTag.logSize());
		ServerLifecycleEvents.SERVER_STARTING.register(ResourcePack::start);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> RunJournalData.get(server).restoreAll(server));
		ServerLifecycleEvents.AFTER_SAVE.register(RunJournalData::afterSave);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			ResourcePack.stop();
			DungeonsServer.stop();
		});
		ServerPlayerEvents.JOIN.register(ResourcePack::onJoin);
		RunController.init();
		ServerPlayerEvents.JOIN.register(RunController::onJoin);
		Visitors.init();
		ServerPlayerEvents.JOIN.register(Visitors::onJoin);
		ServerPlayerEvents.JOIN.register(RunItems::check);
		// Fires before the player is saved, so what they give up isn't saved with them.
		ServerPlayerEvents.LEAVE.register(RunItems::giveUp);
		ServerPlayerEvents.LEAVE.register(ShowOutlines::onLeave);
		ServerPlayerEvents.LEAVE.register(Selector::onLeave);
		ServerEntityEvents.ENTITY_LOAD.register(RunEntities::onEntityLoad);
		ServerEntityEvents.ENTITY_LOAD.register(RunItems::onEntityLoad);
		ServerEntityEvents.ENTITY_LOAD.register(RunMobs::onEntityLoad);
		ServerEntityEvents.ENTITY_LOAD.register(BoardSigns::onEntityLoad);
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			RunScores.onDeath(entity, source);
			TriggerFiring.onDeath(entity);
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> Spectating.allowDeath(entity, source));
		Selector.init();
		// Before DifficultyBoards, so a fallen spectator's right-click is blocked before the board sees it.
		Spectating.init();
		LootCeremony.init();
		Beds.init();
		Rails.init();
		RoomController.init();
		Jigsaws.init();
		Maze.init();
		DifficultyBoards.init();
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			// Runs first, so a Dungeon unlocked this tick can start counting again straight away.
			RunController.tick(server);
			Spectating.tick(server);
			Visitors.tick(server);
			TabTimers.tick(server);
			TriggerFiring.tick(server);
			Rails.tick(server);
			Bridge.tick(server);
			CastleGuards.tick(server);
			Entrances.tick(server);
			Maze.tick(server);
			ArenaEntrance.tick(server);
			LootCeremony.tick(server);
			StoryTeller.tick(server);
			ValleyWeather.tick(server);
			DungeonMusic.tick(server);
			Presents.tick(server);
			RunEntities.tick();
			RunItems.tick(server);
			ToolAbilities.tick(server);
			DungeonsServer.get().preparation().tick(server);
			QueueZones.tick(server);
			DifficultyBoards.tick(server);
			BoardSigns.tick(server);
			StatsBoards.tick(server);
			ShowOutlines.tick(server);
			Selector.tick(server);
			RunJournalData.get(server).flush(server);
		});
	}
}
