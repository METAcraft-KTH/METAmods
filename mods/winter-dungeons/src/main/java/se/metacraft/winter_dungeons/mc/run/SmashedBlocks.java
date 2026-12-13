package se.metacraft.winter_dungeons.mc.run;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import se.metacraft.winter_dungeons.mc.DungeonsMod;

import java.util.List;
import java.util.UUID;

/**
 * Blocks Krampus smashes while charging: those of the {@code dungeons:krampus_smashable} tag without a block entity.
 * They drop nothing and come back through the Run journal ({@link RunJournalData}).
 *
 * <p>The {@code SavedData} ({@code data/dungeons/smashed_blocks.dat}) is only read: older versions of the mod recorded
 * smashed blocks there, and a world last used with one may still have some to put back.
 */
public final class SmashedBlocks extends SavedData {
	static final TagKey<Block> SMASHABLE = TagKey.create(Registries.BLOCK,
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "krampus_smashable"));

	record Smashed(UUID run, String dimension, BlockPos pos, BlockState state) {
		static final Codec<Smashed> CODEC = RecordCodecBuilder.create(i -> i.group(
				UUIDUtil.CODEC.fieldOf("run").forGetter(Smashed::run),
				Codec.STRING.fieldOf("dimension").forGetter(Smashed::dimension),
				BlockPos.CODEC.fieldOf("pos").forGetter(Smashed::pos),
				BlockState.CODEC.fieldOf("state").forGetter(Smashed::state)
		).apply(i, Smashed::new));
	}

	private static final Codec<SmashedBlocks> CODEC = Smashed.CODEC.listOf()
			.xmap(SmashedBlocks::new, data -> data.smashed);

	private static final SavedDataType<SmashedBlocks> TYPE = new SavedDataType<>(
			Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "smashed_blocks"),
			() -> new SmashedBlocks(List.of()), CODEC, null);

	private List<Smashed> smashed;

	private SmashedBlocks(List<Smashed> smashed) {
		this.smashed = List.copyOf(smashed);
	}

	static boolean canSmash(BlockState state) {
		return state.is(SMASHABLE) && !state.hasBlockEntity();
	}

	/** Smashes one block for this Run, if it can be. */
	public static boolean smash(ServerLevel level, BlockPos pos, UUID run) {
		BlockState state = level.getBlockState(pos);
		if (!canSmash(state)) {
			return false;
		}
		RunJournalData.get(level.getServer()).set(level, pos, Blocks.AIR.defaultBlockState(), run);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.5,
				pos.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.1);
		return true;
	}

	/** Blocks an older version of the mod left to be put back. */
	static List<Smashed> leftOver(MinecraftServer server) {
		SmashedBlocks old = server.getDataStorage().get(TYPE);
		return old == null ? List.of() : old.smashed;
	}

	/** They are back in the saved world. */
	static void forget(MinecraftServer server) {
		SmashedBlocks old = server.getDataStorage().get(TYPE);
		if (old != null && !old.smashed.isEmpty()) {
			old.smashed = List.of();
			old.setDirty();
		}
	}
}
