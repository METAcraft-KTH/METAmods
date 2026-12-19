package se.metacraft.winter_dungeons.mc.item;

import eu.pb4.polymer.core.api.item.PolymerItem;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import se.metacraft.winter_dungeons.core.item.ToolAbility;

/** A netherite tool with a power on right-click (SPEC.md section 23). Clients see the vanilla tool with our model. */
class AbilityTool extends Item implements PolymerItem {
	private final ToolAbility ability;
	private final Item vanilla;

	AbilityTool(ToolAbility ability, Item vanilla, Properties properties) {
		super(properties);
		this.ability = ability;
		this.vanilla = vanilla;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		return player instanceof ServerPlayer user && start(user) ? InteractionResult.SUCCESS_SERVER : InteractionResult.PASS;
	}

	/** The power goes before what the vanilla tool does to the block (an axe stripping a log). */
	@Override
	public InteractionResult useOn(UseOnContext context) {
		return context.getPlayer() instanceof ServerPlayer user && start(user) ? InteractionResult.SUCCESS_SERVER
				: super.useOn(context);
	}

	private boolean start(ServerPlayer player) {
		if (!ToolAbilities.start(player, ability)) {
			return false;
		}
		started(player);
		return true;
	}

	void started(ServerPlayer player) {
	}

	@Override
	public Item getPolymerItem(ItemStack stack, PacketContext context) {
		return vanilla;
	}

	@Override
	public Identifier getPolymerItemModel(ItemStack stack, PacketContext context, HolderLookup.Provider lookup) {
		return DungeonItems.id(ability.item());
	}
}
