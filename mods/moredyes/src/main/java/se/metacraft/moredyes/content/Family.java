package se.metacraft.moredyes.content;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.DispenseBehaviorIds;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.BiFunction;

/**
 * Block families that exist per colour. Ids are always {@code moredyes:<color>_<family>}, and
 * {@code tools/gen_assets.py} must emit assets for exactly this list (its FAMILIES table).
 *
 * Order matters: a family may depend on an earlier one (powder on concrete, stairs on wool,
 * candle cake on candle).
 */
public enum Family {
	WOOL("wool", Kind.SIMPLE, Blocks.WOOL.white(), Items.WOOL.white(), null,
			List.of("wool"), List.of("dampens_vibrations", "occludes_vibration_signals", "shears_major_breaking_speed"),
			(item, id) -> item.cookingFuel(ContextIntProviders.COOKING_TIME_WOOL)),
	CARPET("carpet", Kind.CARPET, Blocks.CARPET.white(), Items.CARPET.white(), null,
			List.of("wool_carpets"), List.of("dampens_vibrations", "occludes_vibration_signals"),
			(item, id) -> item.cookingFuel(ContextIntProviders.COOKING_TIME_WOOL_CARPETS)
					.component(DataComponents.EQUIPPABLE, ModContent.wornAs(Equippable.llamaSwag(DyeColor.WHITE), id))),
	CONCRETE("concrete", Kind.SIMPLE, Blocks.CONCRETE.white(), Items.CONCRETE.white(), null,
			List.of("concrete"), List.of("mineable/pickaxe")),
	CONCRETE_POWDER("concrete_powder", Kind.POWDER, Blocks.CONCRETE_POWDER.white(), Items.CONCRETE_POWDER.white(), null,
			List.of("concrete_powders"), List.of("mineable/shovel")),
	TERRACOTTA("terracotta", Kind.SIMPLE, Blocks.DYED_TERRACOTTA.white(), Items.DYED_TERRACOTTA.white(), null,
			List.of("terracotta"), List.of("mineable/pickaxe")),
	GLAZED_TERRACOTTA("glazed_terracotta", Kind.GLAZED, Blocks.GLAZED_TERRACOTTA.white(), Items.GLAZED_TERRACOTTA.white(), null,
			List.of("glazed_terracotta"), List.of("mineable/pickaxe")),
	CANDLE("candle", Kind.CANDLE, Blocks.DYED_CANDLE.white(), Items.DYED_CANDLE.white(), null,
			List.of("candles"), List.of()),
	// Stairs and slabs copy vanilla's white wool/concrete stairs and slabs. The client is told it holds,
	// and is shown under the display, that vanilla shape in the nearest vanilla colour rather than white
	// (ModContent, ShapedBlocks.vanillaShape): the placer's client then predicts a stair or slab where
	// the server puts one (a full-block item predicted a full cube), with the material's placement sound.
	WOOL_STAIRS("wool_stairs", Kind.STAIRS, Blocks.WOOL_STAIRS.white(), Items.WOOL_STAIRS.white(), "wool",
			List.of("stairs", "wool_stairs"), List.of("shears_major_breaking_speed"),
			(item, id) -> item.cookingFuel(ContextIntProviders.COOKING_TIME_WOOL)),
	WOOL_SLAB("wool_slab", Kind.SLAB, Blocks.WOOL_SLAB.white(), Items.WOOL_SLAB.white(), "wool",
			List.of("slabs", "wool_slabs"), List.of("shears_major_breaking_speed"),
			(item, id) -> item.cookingFuel(ContextIntProviders.COOKING_TIME_WOOL_SLABS)),
	CONCRETE_STAIRS("concrete_stairs", Kind.STAIRS, Blocks.CONCRETE_STAIRS.white(), Items.CONCRETE_STAIRS.white(), "concrete",
			List.of("stairs", "concrete_stairs"), List.of("mineable/pickaxe")),
	CONCRETE_SLAB("concrete_slab", Kind.SLAB, Blocks.CONCRETE_SLAB.white(), Items.CONCRETE_SLAB.white(), "concrete",
			List.of("slabs", "concrete_slabs"), List.of("mineable/pickaxe")),
	BED("bed", Kind.BED, Blocks.BED.white(), Items.BED.white(), null,
			List.of("beds"), List.of(),
			(item, id) -> item.stacksTo(1)),
	SHULKER_BOX("shulker_box", Kind.SHULKER_BOX, Blocks.DYED_SHULKER_BOX.white(), Items.DYED_SHULKER_BOX.white(), null,
			List.of("shulker_boxes"), List.of(),
			(item, id) -> item.stacksTo(1).component(DataComponents.CONTAINER, ItemContainerContents.EMPTY).dispensed(DispenseBehaviorIds.SHULKER_BOX)),
	STAINED_GLASS("stained_glass", Kind.GLASS, Blocks.STAINED_GLASS.white(), Items.STAINED_GLASS.white(), null,
			List.of(), List.of("impermeable", "blocks_motion_no_leaves")),
	STAINED_GLASS_PANE("stained_glass_pane", Kind.PANE, Blocks.STAINED_GLASS_PANE.white(), Items.STAINED_GLASS_PANE.white(), "stained_glass",
			List.of(), List.of("blocks_motion_no_leaves")),
	// no item: made by putting a candle on a cake
	CANDLE_CAKE("candle_cake", Kind.CANDLE_CAKE, Blocks.DYED_CANDLE_CAKE.white(), null, "candle",
			List.of(), List.of("candle_cakes"));

	public enum Kind { SIMPLE, POWDER, GLAZED, CARPET, CANDLE, STAIRS, SLAB, BED, SHULKER_BOX, GLASS, PANE, CANDLE_CAKE }

	/** family suffix in ids and asset names */
	public final String id;
	public final Kind kind;
	/** the vanilla white block whose properties (sound, hardness, tool) are copied */
	public final Block template;
	/**
	 * the vanilla item a client is told it holds; drives its placement prediction (shape, sound). Null:
	 * none. Stairs and slabs use this family's vanilla item in the colour's nearest dye instead.
	 */
	public final @Nullable Item clientItem;
	/** the family this one is made of / depends on (stairs of wool, cake with candle) */
	public final @Nullable String material;
	/** block and item tags */
	public final List<String> tags;
	public final List<String> blockTags;
	private final BiFunction<Item.Properties, Identifier, Item.Properties> itemSetup;

	Family(String id, Kind kind, Block template, @Nullable Item clientItem, @Nullable String material,
			List<String> tags, List<String> blockTags) {
		this(id, kind, template, clientItem, material, tags, blockTags, (item, itemId) -> item);
	}

	Family(String id, Kind kind, Block template, @Nullable Item clientItem, @Nullable String material,
			List<String> tags, List<String> blockTags, BiFunction<Item.Properties, Identifier, Item.Properties> itemSetup) {
		this.id = id;
		this.kind = kind;
		this.template = template;
		this.clientItem = clientItem;
		this.material = material;
		this.tags = tags;
		this.blockTags = blockTags;
		this.itemSetup = itemSetup;
	}

	Item.Properties setUpItem(Item.Properties properties, Identifier itemId) {
		return itemSetup.apply(properties, itemId);
	}

	public static Family byId(String id) {
		for (Family f : values()) {
			if (f.id.equals(id)) return f;
		}
		throw new IllegalArgumentException("No family " + id);
	}

	public boolean hasItem() {
		return clientItem != null;
	}

	public Family materialFamily() {
		return byId(material);
	}
}
