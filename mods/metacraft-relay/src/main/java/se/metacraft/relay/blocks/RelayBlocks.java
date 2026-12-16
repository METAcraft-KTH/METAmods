package se.metacraft.relay.blocks;

import eu.pb4.polymer.soundpatcher.api.SoundPatcher;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import se.metacraft.relay.Relay;
import se.metacraft.relay.blocks.block.RelayBlock;

import java.util.function.Function;

public class RelayBlocks {

	public static final Holder.Reference<Block> RELAY = register(
			"relay", RelayBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).instrument(
					NoteBlockInstrument.BASEDRUM
			).requiresCorrectToolForDrops().strength(50.0F, 1200.0F).lightLevel(
					(state) -> RelayBlock.getLightLevel(state, 15)
			)
	);

	public static void init() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			server.registryAccess().get(BlockSoundSets.STONE).ifPresent(
				wood -> wood.value().breakSound().ifPresent(s -> SoundPatcher.convertIntoServerSound(s.value()))
			);
		});
		SoundPatcher.forceBlockSoundSetIntoServerSounds(BlockSoundSets.WOOD);
	}

	private static Holder.Reference<Block> register(String id, Function<BlockBehaviour.Properties, Block> creator, BlockBehaviour.Properties settings) {
		var key = ResourceKey.create(Registries.BLOCK, Relay.getID(id));
		return Registry.registerForHolder(BuiltInRegistries.BLOCK, key, creator.apply(settings.setId(key)));
	}

}
