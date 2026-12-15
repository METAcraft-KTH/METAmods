package se.metacraft.winter_dungeons.mc.item;

import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.UseCooldown;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import se.metacraft.lib.CreativeTabNamespaces;
import se.metacraft.winter_dungeons.core.item.ToolAbility;
import se.metacraft.winter_dungeons.core.util.Clock;
import se.metacraft.winter_dungeons.mc.DungeonsMod;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** The mod's own items (SPEC.md section 23), server-side (Polymer). The tools have the vanilla netherite tools' values. */
public final class DungeonItems {
	/** {@code use_cooldown} names the cooldown group for clients; the real cooldown follows when the power ends. */
	private static final float ONE_TICK = 1f / Clock.TICKS_PER_SECOND;

	public static final Item ELF_SCYTHE = register(ToolAbility.SCYTHE.item(), "Evil Elf Scythe",
			ChatFormatting.DARK_GREEN, ElfScythe::new,
			new Item.Properties().sword(ToolMaterial.NETHERITE, 3, -2.4f).fireResistant(),
			List.of("Invisibility and Strength II for 10s"), List.of("Right-click to use (2 min cooldown)"));

	public static final Item SANTAS_ELF_PICKAXE = register(ToolAbility.PICKAXE.item(), "Santa's Elf's Pickaxe",
			ChatFormatting.RED, SantasElfPickaxe::new,
			new Item.Properties().pickaxe(ToolMaterial.NETHERITE, 1, -2.8f).fireResistant()
					.delayedComponent(DataComponents.ENCHANTMENTS, context -> {
						var enchantments = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
						enchantments.set(context.getOrThrow(Enchantments.EFFICIENCY), 5);
						enchantments.set(context.getOrThrow(Enchantments.UNBREAKING), 3);
						return enchantments.toImmutable();
					}),
			List.of("Instantly mines stone and deepslate for 1 min"), List.of("Right-click to use (5 min cooldown)"));

	public static final Item SANTAS_ELF_AXE = register(ToolAbility.AXE.item(), "Santa's Elf's Axe",
			ChatFormatting.RED, SantasElfAxe::new,
			new Item.Properties().axe(ToolMaterial.NETHERITE, 5, -3).fireResistant(),
			List.of("One log fells the whole tree for 1 min"), List.of("Right-click to use (5 min cooldown)"));

	public static final Item SNOWBALL_LAUNCHER = register(SnowballLauncherItem.ID, "Snowball Launcher",
			ChatFormatting.GRAY, SnowballLauncherItem::new,
			new Item.Properties().stacksTo(1),
			List.of("Freezes whoever it hits"), List.of("Right-click to fire", "Sneak + right-click to switch mode"));

	private DungeonItems() {
	}

	public static void init() {
		CreativeTabNamespaces.add(DungeonsMod.NAMESPACE);
		ToolAbilities.init();
		SantasElfAxe.init();
		SnowballLauncherItem.init();
	}

	static Item of(ToolAbility ability) {
		return switch (ability) {
			case PICKAXE -> SANTAS_ELF_PICKAXE;
			case AXE -> SANTAS_ELF_AXE;
			case SCYTHE -> ELF_SCYTHE;
		};
	}

	/** One of the item with this id path, e.g. {@code elf_scythe}. */
	public static ItemStack stack(String path) {
		return new ItemStack(BuiltInRegistries.ITEM.getValue(id(path)));
	}

	public static boolean isOurs(ItemStack stack) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(DungeonsMod.NAMESPACE);
	}

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, path);
	}

	static Component line(String text, ChatFormatting colour) {
		return Component.literal(text).withStyle(style -> style.withItalic(false).withColor(colour));
	}

	/** The tooltip looks like metacraft-skins' tokens: what it does in blue, a blank line, how to use it in gray. */
	private static Item register(String path, String name, ChatFormatting colour, Function<Item.Properties, Item> item,
			Item.Properties properties, List<String> powers, List<String> controls) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(path));
		List<Component> lines = new ArrayList<>();
		powers.forEach(power -> lines.add(line(power, ChatFormatting.BLUE)));
		lines.add(Component.empty());
		controls.forEach(control -> lines.add(line(control, ChatFormatting.GRAY)));
		Item registered = Registry.register(BuiltInRegistries.ITEM, key, item.apply(properties.setId(key)
				.component(DataComponents.LORE, new ItemLore(lines))
				.component(DataComponents.USE_COOLDOWN, new UseCooldown(ONE_TICK, Optional.of(id(path))))));
		// Not in the properties: vanilla puts the translation key (item.dungeons...) over a name set there.
		DefaultItemComponentEvents.MODIFY.register(context -> context.modify(registered, (components, lookup, changed) ->
				components.set(DataComponents.ITEM_NAME, Component.literal(name).withStyle(colour, ChatFormatting.BOLD))));
		return registered;
	}
}
