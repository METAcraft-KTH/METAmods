package se.metacraft.moredyes.content;

import eu.pb4.polymer.blocks.api.BlockModelType;
import eu.pb4.polymer.blocks.api.PolymerBlockResourceUtils;
import eu.pb4.polymer.core.api.block.PolymerBlock;
import eu.pb4.polymer.core.api.block.PolymerBlockUtils;
import eu.pb4.polymer.core.api.item.PolymerCreativeModeTabUtils;
import eu.pb4.polymer.soundpatcher.api.SoundPatcher;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.Holder;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import se.metacraft.moredyes.MoreDyes;
import se.metacraft.moredyes.banner.BannerPatterns;
import se.metacraft.moredyes.color.ModColor;
import se.metacraft.moredyes.color.ModColors;
import se.metacraft.moredyes.content.block.ColoredBlocks;
import se.metacraft.moredyes.content.block.ContainerBlocks;
import se.metacraft.moredyes.content.block.GlassBlocks;
import se.metacraft.moredyes.content.block.ModFlower;
import se.metacraft.moredyes.content.block.ShapedBlocks;
import se.metacraft.moredyes.content.item.ColoredBlockItem;
import se.metacraft.moredyes.content.item.ModBundleItem;
import se.metacraft.moredyes.content.item.ModCushionItem;
import se.metacraft.moredyes.content.item.ModDyeItem;
import se.metacraft.moredyes.content.item.ModHarnessItem;
import se.metacraft.moredyes.sign.SignColors;
import net.minecraft.core.Registry;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import se.metacraft.moredyes.cushion.Cushions;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Registers every colour × family. Nothing here knows a colour id; it loops over
 * {@link ModColors#all()} and {@link Family#values()}, which is what keeps a new colour a data change.
 */
public final class ModContent {
	private static final Map<ModColor, ModDyeItem> DYES = new LinkedHashMap<>();
	private static final Map<ModColor, ModBundleItem> BUNDLES = new LinkedHashMap<>();
	private static final Map<ModColor, ModHarnessItem> HARNESSES = new LinkedHashMap<>();
	private static final Map<ModColor, Item> FLOWERS = new LinkedHashMap<>();
	private static final Map<ModColor, Item> CUSHIONS = new LinkedHashMap<>();
	private static final Map<ModColor, Map<Family, Block>> BLOCKS = new LinkedHashMap<>();

	private ModContent() {}

	public static ModDyeItem dye(ModColor color) {
		return DYES.get(color);
	}

	public static Block block(ModColor color, Family family) {
		Map<Family, Block> m = BLOCKS.get(color);
		return m == null ? null : m.get(family);
	}

	public static Map<ModColor, ModDyeItem> dyes() {
		return Collections.unmodifiableMap(DYES);
	}

	public static ModBundleItem bundle(ModColor color) {
		return BUNDLES.get(color);
	}

	public static ModHarnessItem harness(ModColor color) {
		return HARNESSES.get(color);
	}

	public static Item cushion(ModColor color) {
		return CUSHIONS.get(color);
	}

	public static Item flower(ModColor color) {
		return FLOWERS.get(color);
	}

	public static Collection<Item> flowers() {
		return Collections.unmodifiableCollection(FLOWERS.values());
	}

	/**
	 * Vanilla's {@code equippable} for the white variant of something, worn as our equipment asset
	 * {@code moredyes:<id>}: same slot, sounds and wearers, our look.
	 */
	static Equippable wornAs(Equippable white, Identifier asset) {
		return new Equippable(white.slot(), white.equipSound(), Optional.of(ResourceKey.create(EquipmentAssets.ROOT_ID, asset)),
				white.cameraOverlay(), white.allowedEntities(), white.dispensable(), white.swappable(), white.damageOnHurt(),
				white.equipOnInteract(), white.canBeSheared(), white.shearingSound());
	}

	/** Every item of a colour, in creative-tab order. */
	public static List<Item> items(ModColor color) {
		List<Item> items = new ArrayList<>();
		items.add(DYES.get(color));
		items.add(BUNDLES.get(color));
		items.add(HARNESSES.get(color));
		items.add(FLOWERS.get(color));
		items.add(CUSHIONS.get(color));
		for (Family family : Family.values()) {
			if (family.hasItem()) items.add(BLOCKS.get(color).get(family).asItem());
		}
		return items;
	}

	public static void register() {
		Looks.plan(ModColors.all().size());
		for (ModColor color : ModColors.all()) {
			registerColor(color);
		}
		registerCreativeTab();
		patchDonorSounds();
		for (BlockModelType type : new BlockModelType[]{BlockModelType.FULL_BLOCK, BlockModelType.TRIPWIRE_FLAT,
				BlockModelType.LEAVES, BlockModelType.BARS_CENTER, BlockModelType.BARS_NORTH_EAST_SOUTH_WEST_WATERLOGGED}) {
			MoreDyes.LOGGER.info("[{}] Polymer pool {}: {} states left after registration",
					MoreDyes.MOD_ID, type, PolymerBlockResourceUtils.getBlocksLeft(type));
		}
	}

	private static void registerColor(ModColor color) {
		registerDye(color);
		registerBundle(color);
		registerHarness(color);
		registerFlower(color);
		registerCushion(color);
		registerFamilies(color);
	}

	private static void registerDye(ModColor color) {
		Identifier dyeId = id(color.id() + "_dye");
		DYES.put(color, registerItem(dyeId, new ModDyeItem(itemProperties(dyeId), color, dyeId)));
	}

	private static void registerBundle(ModColor color) {
		Identifier bundleId = id(color.id() + "_bundle");
		BUNDLES.put(color, registerItem(bundleId, new ModBundleItem(itemProperties(bundleId)
				.stacksTo(1).component(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY), bundleId)));
	}

	private static void registerHarness(ModColor color) {
		Identifier harnessId = id(color.id() + "_harness");
		HARNESSES.put(color, registerItem(harnessId, new ModHarnessItem(itemProperties(harnessId)
				.stacksTo(1).delayedComponent(DataComponents.EQUIPPABLE, lookup -> wornAs(Equippable.harness(lookup, DyeColor.WHITE), harnessId)), harnessId)));
	}

	private static void registerFlower(ModColor color) {
		Identifier flowerId = id(color.id() + "_flower");
		Block flower = registerBlock(flowerId, new ModFlower(blockProperties(Blocks.TORCHFLOWER, flowerId)
				.mapColor(color.mapColor()), flowerId), Blocks.TORCHFLOWER);
		FLOWERS.put(color, registerItem(flowerId, new ColoredBlockItem(flower, itemProperties(flowerId)
				.useBlockDescriptionPrefix().compostable(ContextIntProviders.COMPOSTABLE_MEDIUM_HIGH),
				flowerId, Items.TORCHFLOWER)));
		Identifier pottedId = id("potted_" + flowerId.getPath());
		requireAsset("items/" + pottedId.getPath() + ".json", pottedId);
		registerBlock(pottedId, new ModFlower.Potted(flower, blockProperties(Blocks.POTTED_TORCHFLOWER, pottedId), pottedId),
				Blocks.POTTED_TORCHFLOWER);
	}

	private static void registerCushion(ModColor color) {
		Identifier cushionId = id(color.id() + "_cushion");
		CUSHIONS.put(color, registerItem(cushionId, new ModCushionItem(itemProperties(cushionId)
				.stacksTo(16).cookingFuel(ContextIntProviders.COOKING_TIME_WOOL_SLABS)
				.component(DataComponents.CUSHION_COLOR, DyeColor.WHITE)
				.component(Cushions.ITEM_COLOR, color.id()), cushionId)));
	}

	private static void registerFamilies(ModColor color) {
		Map<Family, Block> blocks = new EnumMap<>(Family.class);
		BLOCKS.put(color, blocks);
		DyeColor nearest = SignColors.nearestDye(color);
		for (Family family : Family.values()) {
			Identifier blockId = id(color.id() + "_" + family.id);
			// Stairs and slabs are shown, and held, as vanilla's in the nearest colour (ShapedBlocks).
			boolean shaped = family.kind == Family.Kind.STAIRS || family.kind == Family.Kind.SLAB;
			Block shown = shaped ? ShapedBlocks.vanillaShape(family, nearest) : null;
			BlockBehaviour.Properties props = blockProperties(family.template, blockId).mapColor(color.mapColor());
			Block block = registerBlock(blockId, createBlock(color, family, blocks, shown, props, blockId), family.template);
			blocks.put(family, block);
			if (!family.hasItem()) continue;
			registerItem(blockId, new ColoredBlockItem(block,
					family.setUpItem(itemProperties(blockId).useBlockDescriptionPrefix(), blockId),
					blockId, shaped ? shown.asItem() : family.clientItem));
		}
	}

	private static Block createBlock(ModColor color, Family family, Map<Family, Block> made, Block shown,
			BlockBehaviour.Properties props, Identifier blockId) {
		return switch (family.kind) {
			case SIMPLE -> new ColoredBlocks.Simple(props, blockId);
			case POWDER -> new ColoredBlocks.Powder(made.get(Family.CONCRETE), props, blockId);
			case GLAZED -> new ColoredBlocks.Glazed(props, blockId);
			case CARPET -> new ColoredBlocks.Carpet(props, blockId);
			case CANDLE -> new ColoredBlocks.Candle(props, blockId);
			case STAIRS -> new ShapedBlocks.Stairs(made.get(family.materialFamily()), shown, props, blockId);
			case SLAB -> new ShapedBlocks.Slab(made.get(family.materialFamily()), shown, props, blockId);
			case BED -> new ContainerBlocks.Bed(props, blockId);
			case SHULKER_BOX -> new ContainerBlocks.ShulkerBox(props, blockId);
			case GLASS -> new GlassBlocks.Glass(props, blockId);
			case PANE -> new GlassBlocks.Pane(made.get(family.materialFamily()), props, blockId);
			case CANDLE_CAKE -> new ColoredBlocks.CandleCake((ColoredBlocks.Candle) made.get(family.materialFamily()),
					props, id(color.id() + "_" + family.materialFamily().id));
		};
	}

	private static BlockBehaviour.Properties blockProperties(Block template, Identifier id) {
		return BlockBehaviour.Properties.ofFullCopy(template).setId(ResourceKey.create(Registries.BLOCK, id));
	}

	private static Item.Properties itemProperties(Identifier id) {
		return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id));
	}

	private static Block registerBlock(Identifier id, Block block, Block template) {
		Registry.register(BuiltInRegistries.BLOCK, id, block);
		collectDonorSounds(block);
		FlammableBlockRegistry fire = FlammableBlockRegistry.getDefaultInstance();
		fire.add(block, fire.get(template));
		return block;
	}

	private static <T extends Item> T registerItem(Identifier id, T item) {
		requireAsset("items/" + id.getPath() + ".json", id);
		return Registry.register(BuiltInRegistries.ITEM, id, item);
	}

	private static void registerCreativeTab() {
		Identifier tabId = id("main");
		CreativeModeTab tab = PolymerCreativeModeTabUtils.builder()
				.title(Component.translatable("itemGroup." + MoreDyes.MOD_ID))
				.icon(() -> new ItemStack(DYES.values().iterator().next()))
				.displayItems((params, output) -> {
					for (ModColor color : ModColors.all()) {
						for (Item item : items(color)) output.accept(item);
						output.accept(BannerPatterns.colouredBanner(color, params.holders()));
					}
				})
				.build();
		PolymerCreativeModeTabUtils.registerPolymerCreativeModeTab(tabId, tab);
	}

	private static final Set<BlockState> BLOCKS_TO_PATCH = new LinkedHashSet<>();

	/**
	 * The client plays step, mining, fall, break and place sounds from the vanilla block it is shown
	 * (a note block for wool, a tripwire for carpet, leaves for glass), which no per-packet override
	 * can reach. Wherever that differs from our block's own sounds, both sound types go server-driven:
	 * polymer-sound-patcher silences the client's guess and has the server send ours, on every break
	 * and mining hit (it watches levelEvent), step, fall and placement. Ours goes too because polymer
	 * 0.18.4 sends a break sound only when the client's block state sounds converted, not the break
	 * event's state, and because the placer's client predicts ours from the client item. Blast radius: every vanilla block sharing one of those sound types
	 * gets it from the server as well (the same sound, a tick later).
	 */
	private static void collectDonorSounds(Block block) {
		if (!(block instanceof PolymerBlock)) return;
		BLOCKS_TO_PATCH.addAll(block.getStateDefinition().getPossibleStates());
	}

	/** The vanilla state the client sees for {@code state}. */
	public static BlockState clientState(BlockState state) {
		return PolymerBlockUtils.getPolymerBlockState(state, null);
	}

	/** The vanilla state whose break sound and particles the client shows when {@code state} breaks. */
	public static BlockState breakEventClientState(PolymerBlock polymer, BlockState state) {
		BlockState sent = PolymerBlockUtils.getBlockBreakBlockStateSafely(polymer, state, PolymerBlockUtils.NESTED_DEFAULT_DISTANCE, null);
		return PolymerBlockUtils.getPolymerBlockState(sent, null);
	}

	public static boolean sameSounds(BlockSoundSet a, BlockSoundSet b) {
		return a == b || soundEvents(a).stream().map(sound -> sound.flatMap(Holder::unwrapKey).map(ResourceKey::identifier)).toList()
				.equals(soundEvents(b).stream().map(sound -> sound.flatMap(Holder::unwrapKey).map(ResourceKey::identifier)).toList());
	}

	public static List<Optional<Holder<SoundEvent>>> soundEvents(BlockSoundSet type) {
		return List.of(type.stepSound(), type.stepSound(), type.stepSound(), type.stepSound(), type.stepSound());
	}

	private static void patchDonorSounds() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			Set<BlockSoundSet> serverSounds = new LinkedHashSet<>();
			for (var state : BLOCKS_TO_PATCH) {
				BlockSoundSet ours = state.getSounds(server.overworld());
				boolean differs = false;
				if (state.getBlock() instanceof PolymerBlock polymer) {
					for (BlockState shown : List.of(clientState(state), breakEventClientState(polymer, state))) {
						if (!sameSounds(shown.getSounds(server.overworld()), ours)) {
							if (serverSounds.add(shown.getSounds(server.overworld()))) {
								MoreDyes.LOGGER.info("[{}] {} is shown as {} whose sounds differ", MoreDyes.MOD_ID, state, shown);
							}
							differs = true;
						}
					}
					if (differs) serverSounds.add(ours);
				}
			}
			for (var type : serverSounds) {
				for (var event : soundEvents(type)) {
					// the patcher only moves vanilla sounds; a modded one is never predicted by the client anyway
					if (event.flatMap(Holder::unwrapKey).map(r -> r.identifier().getNamespace().equals(Identifier.DEFAULT_NAMESPACE)).orElse(false)) {
						SoundPatcher.convertIntoServerSound(event.get().value());
					}
				}
				MoreDyes.LOGGER.info(
					"[{}] sound type '{}' made server-driven",
					MoreDyes.MOD_ID,
					type.breakSound().flatMap(Holder::unwrapKey).map(ResourceKey::identifier).orElse(null)
				);
			}
		});
	}

	/**
	 * The jar must carry the generated asset for everything it registers; a missing one means the
	 * build skipped {@code genAssets} and the pack would show missing models. Fail at startup instead.
	 */
	private static void requireAsset(String path, Identifier what) {
		if (System.getProperty("fabric-api.datagen") != null) return; // the run that creates them
		if (MoreDyes.class.getResource("/assets/" + MoreDyes.MOD_ID + "/" + path) == null) {
			throw new IllegalStateException("[" + MoreDyes.MOD_ID + "] generated asset assets/" + MoreDyes.MOD_ID + "/"
					+ path + " is missing for " + what + " — run ./gradlew runDatagen before building");
		}
	}

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MoreDyes.MOD_ID, path);
	}
}
