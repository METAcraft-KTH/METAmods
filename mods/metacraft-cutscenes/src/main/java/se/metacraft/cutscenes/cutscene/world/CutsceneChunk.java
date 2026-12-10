package se.metacraft.cutscenes.cutscene.world;

import java.util.HashSet;
import java.util.Set;

import eu.pb4.polymer.common.impl.CommonImplPacketKeys;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.fabricmc.fabric.api.networking.v1.context.PacketContextProvider;
import net.fabricmc.fabric.impl.networking.context.PacketContextImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import se.metacraft.cutscenes.compat.AntiXray;
import se.metacraft.lib.compat.IsLoaded;

public class CutsceneChunk extends LevelChunk {

	private final Set<BlockPos> changedBlocks = new HashSet<>();

	protected final CutsceneLevel world;

	public CutsceneChunk(LevelChunk chunk, CutsceneLevel world) {
		super(world, chunk.getPos());
		this.world = world;
		var ctx = new PacketContextImpl(new Connection(PacketFlow.CLIENTBOUND));
		ctx.set(PacketContextImpl.REGISTRY_ACCESS, world.getServer().registryAccess());
		ctx.set(PacketContextImpl.SERVER_INSTANCE, world.getServer());
		ctx.set(CommonImplPacketKeys.HOLDER_LOOKUP, world.getServer().registryAccess());
		PacketContext.runWithContext(
				new PacketContextProvider() {
					@Override
					public PacketContext getPacketContext() {
						return ctx;
					}
				},
				() -> {
					runAntiXray(
						() -> {
							this.replaceWithPacketData(
								chunk.getPos().x(), chunk.getPos().z(),
								new ClientboundLevelChunkPacketData(chunk)
							);
						},
						chunk
					);
					this.setFullStatus(chunk::getFullStatus);
					setLoaded(true);
					registerAllBlockEntitiesAfterLevelLoad();
				}
		);
	}

	private static void runAntiXray(Runnable run, LevelChunk chunk) {
		if (IsLoaded.ANTIXRAY.isLoaded()) {
			AntiXray.runWithChunkPacketInfo(run, chunk);
		} else {
			run.run();
		}
	}

	@Override
	public BlockState setBlockState(BlockPos pos, BlockState state, int flags) {
		changedBlocks.add(pos.immutable());
		return super.setBlockState(pos, state, flags);
	}

	@Override
	public void setBlockEntity(BlockEntity blockEntity) {
		changedBlocks.add(blockEntity.getBlockPos());
		super.setBlockEntity(blockEntity);
	}

	@Override
	public void removeBlockEntity(BlockPos pos) {
		changedBlocks.add(pos.immutable());
		super.removeBlockEntity(pos);
	}

	@Override
	public void clearAllBlockEntities() {
		changedBlocks.clear();
		super.clearAllBlockEntities();
	}

	public Set<BlockPos> getChangedBlocks() {
		return changedBlocks;
	}

	private Entity copyEntityAndPassengers(Entity entity) {
		var existing = world.getEntities().get(entity.getUUID());
		if (existing != null) {
			return null;
		}
		var newEntity = entity.getType().create(world, EntitySpawnReason.LOAD);
		if (newEntity == null) return null;
		var id = newEntity.getUUID();
		newEntity.restoreFrom(entity);
		newEntity.setUUID(id);
		world.getCutsceneEntityManager().addEntityToHide(entity.getUUID());
		world.addDuringTeleport(newEntity);
		if (entity.isVehicle()) {
			for (var passenger : entity.getPassengers()) {
				var newPassenger = copyEntityAndPassengers(passenger);
				if (newPassenger != null) {
					newPassenger.startRiding(newEntity, true, false);
				}
			}
		}
		return newEntity;
	}

	public void fetchEntitiesFromActualWorld() {
		world.getActualWorld().getEntitiesOfClass(
				Entity.class, AABB.encapsulatingFullBlocks(
						new BlockPos(getPos().getMinBlockX(), world.getMinY(), getPos().getMinBlockZ()),
						new BlockPos(getPos().getMaxBlockX(), world.getMaxY(), getPos().getMaxBlockZ())
				),
				entity -> !entity.isPassenger() && entity.chunkPosition().equals(this.getPos())
		).forEach(this::copyEntityAndPassengers);
	}
}
