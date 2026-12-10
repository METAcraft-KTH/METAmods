package se.metacraft.ovvar.content.item;

import eu.pb4.polymer.core.api.item.PolymerItem;
import se.metacraft.ovvar.Ovvar;
import se.metacraft.ovvar.content.Chapter;
import se.metacraft.ovvar.content.ModComponents;
import se.metacraft.ovvar.content.Piece;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;


/**
 * The rolled-up top of an ovve: a companion stack the mod places in the chest slot while the
 * ovve in the legs slot has its top up and nothing else is worn there. It is never a real
 * possession — outside that slot it deletes itself, it can't be dropped, and deaths clear it first.
 * Real chest armour goes on over it as usual (right-click or swap in the inventory; the top yields).
 */
public final class OvveTopItem extends Item implements PolymerItem {
	public final Chapter chapter;
	private final Identifier id;

	public OvveTopItem(Properties properties, Chapter chapter, Identifier id) {
		super(properties);
		this.chapter = chapter;
		this.id = id;
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
		if (slot != EquipmentSlot.CHEST || !(entity instanceof LivingEntity wearer) || !OvveTop.wantsTop(wearer.getItemBySlot(EquipmentSlot.LEGS))) {
			stack.setCount(0);
		}
	}

	@Override
	public Item getPolymerItem(ItemStack stack, PacketContext context) {
		return Items.LEATHER_CHESTPLATE;
	}

	/** A model that draws nothing: the companion sits in the chest slot to render the sleeves, but must
	 *  not show as a phantom chestplate in the wearer's own inventory. The body still renders from the
	 *  equipment asset (set in {@link OvveTop#dress}), which the inventory model does not touch. */
	private static final Identifier BLANK_MODEL = Identifier.fromNamespaceAndPath(Ovvar.MOD_ID, "blank");

	@Override
	public Identifier getPolymerItemModel(ItemStack stack, PacketContext context, HolderLookup.Provider lookup) {
		return BLANK_MODEL;
	}

	@Override
	public ItemStack getPolymerItemStack(ItemStack stack, TooltipFlag flag, PacketContext context, HolderLookup.Provider lookup) {
		ItemStack out = PolymerItem.super.getPolymerItemStack(stack, flag, context, lookup);
		OvveTop.dress(out, stack.get(DataComponents.EQUIPPABLE), stack, chapter, Piece.TOP, false, context, lookup);
		out.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(false, true, TooltipDisplay.DEFAULT.hiddenComponents()));   // no hover tooltip: the slot reads as empty
		if (Boolean.TRUE.equals(stack.get(ModComponents.GARMENT_GLINT))) out.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);   // an enchanted ovve's sleeves
		return out;
	}
}
