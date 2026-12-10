package se.metacraft.portable_jukebox.block;

import eu.pb4.polymer.virtualentity.api.attachment.BlockBoundAttachment;
import eu.pb4.polymer.virtualentity.api.data.DisplayEntityData;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.NonNull;
import se.metacraft.lib.util.EntityRef;
import se.metacraft.lib.util.TaskScheduler;
import se.metacraft.portable_jukebox.gui.BoomboxStorageInventory;
import se.metacraft.portable_jukebox.item.BoomboxItem;
import se.metacraft.portable_jukebox.item.components.Autoplay;

public class BoomboxBlockEntity extends BlockEntity implements Container {

	private static final String BOOMBOX = "Jukebox"; //Careful, this is used by a datafixer!

	private ItemStack boombox = ItemStack.EMPTY;

	public BoomboxBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	public BoomboxBlockEntity(BlockPos pos, BlockState state) {
		super(BoomboxBlocks.BlockEntities.BOOMBOX, pos, state);
	}

	public void setBoombox(ItemStack boombox) {
		this.boombox = boombox;
		migrateLegacy();
		fixModel();
	}

	public ItemStack getBoombox() {
		return boombox;
	}

	@Override
	public void loadAdditional(ValueInput nbt) {
		super.loadAdditional(nbt);
		boombox = nbt.read(BOOMBOX, ItemStack.CODEC).orElse(ItemStack.EMPTY);
		fixModel();
	}

	@Override
	public void setLevel(@NonNull Level level) {
		super.setLevel(level);
		if (!level.isClientSide()) {
			TaskScheduler.scheduleImmediately(level.getServer(), () -> {
				migrateLegacy();
				fixModel();
			});
		}
	}

	/** Moves a disc from before discs kept their slots into the storage, or drops it if there is no room. */
	@Deprecated(forRemoval = true) // Remove in season 7.
	public void migrateLegacy() {
		if (level == null || level.isClientSide() || Autoplay.legacyDisc(boombox).isEmpty()) return;
		var left = Autoplay.migrateLegacy(boombox);
		Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, left);
		setChanged();
	}

	private void fixModel() {
		if (level == null || boombox.isEmpty() || level.isClientSide()) return;
		var attachment = BlockBoundAttachment.get(level, getBlockPos());
		if (attachment == null) return;
		attachment.holder().getElements().stream().filter(
			element -> element instanceof ItemDisplayElement
		).findAny().ifPresent(element -> {
			var e = ((ItemDisplayElement) element);
			e.getItem().set(DataComponents.ITEM_MODEL, boombox.get(DataComponents.ITEM_MODEL));
			e.getSyncedData().set(DisplayEntityData.Item.ITEM, e.getItem(), true);
			var dirty = e.getSyncedData().getDirtyEntries();
			if (dirty != null) {
				attachment.holder().sendPacket(
					new ClientboundSetEntityDataPacket(e.getEntityId(), dirty)
				);
			}
		});
	}

	@Override
	public void saveAdditional(ValueOutput nbt) {
		super.saveAdditional(nbt);
		if (!boombox.isEmpty()) {
			nbt.store(BOOMBOX, ItemStack.CODEC, boombox);
		}
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState oldState) {
		//Prevent the disc from being ejected when broken (the default behaviour of this function is to drop all items in the inventory).
	}

	@Override
	public void applyImplicitComponents(@NonNull DataComponentGetter components) {
		// Don't store any components in the block, they're all stored inside the item.
		for (var component : BuiltInRegistries.DATA_COMPONENT_TYPE) {
			components.get(component);
		}
	}

	@Override
	public void removeComponentsFromTag(
		final @NonNull ValueOutput output
	) {
		super.removeComponentsFromTag(output);
		output.discard(BOOMBOX);
	}

	@Override
	public void clearContent() {
		storage().clearContent();
	}

	private BoomboxStorageInventory storage() {
		return new BoomboxStorageInventory(boombox, this::setChanged, false);
	}

	@Override
	public int getContainerSize() {
		return storage().getContainerSize();
	}

	@Override
	public boolean isEmpty() {
		return storage().isEmpty();
	}

	@Override
	public ItemStack getItem(int slot) {
		return storage().getItem(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		return storage().removeItem(slot, count);
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return storage().removeItemNoUpdate(slot);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		var prev = BoomboxItem.getDiscFromBoombox(boombox).orElse(ItemStack.EMPTY);
		storage().setItem(slot, stack);
		BoomboxItem.updateStackChange(EntityRef.fromBlock(this), prev, boombox);
	}

	@Override
	public int getMaxStackSize() {
		return 1;
	}

	@Override
	public boolean stillValid(Player player) {
		return Container.stillValidBlockEntity(this, player);
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return stack.has(DataComponents.JUKEBOX_PLAYABLE) && this.getItem(slot).isEmpty();
	}

	@Override
	public boolean canTakeItem(Container hopperInventory, int slot, ItemStack stack) {
		return hopperInventory.hasAnyMatching(ItemStack::isEmpty);
	}
}
