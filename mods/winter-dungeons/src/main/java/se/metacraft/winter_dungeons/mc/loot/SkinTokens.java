package se.metacraft.winter_dungeons.mc.loot;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import se.metacraft.skins.MetacraftSkins;
import se.metacraft.skins.SkinFolder;
import se.metacraft.skins.SkinSummary;
import se.metacraft.skins.Skins;
import se.metacraft.skins.item.SkinToken;
import se.metacraft.winter_dungeons.core.loot.SkinLoot;
import se.metacraft.winter_dungeons.core.score.Rank;

import java.util.Optional;
import java.util.Random;

/**
 * METAcraft Skins' Skin Tokens in the loot ceremony ({@link SkinLoot}). The only class that names that mod's types: use
 * it only if {@code metacraft-skins} is loaded.
 */
public final class SkinTokens {
	static final String MOD = "metacraft-skins";

	private SkinTokens() {
	}

	/** The Skin Token in one chest; empty if it holds normal loot. */
	static Optional<ItemStack> roll(Rank rank, boolean lucky, Random random) {
		return SkinLoot.roll(rank, lucky, random, SkinTokens::usable).map(skin -> SkinToken.of(skin, 1));
	}

	/** Whether the server has this skin and it loaded. */
	public static boolean usable(String skin) {
		Skins skins = MetacraftSkins.skins();
		return skins != null && skins.skin(skin).filter(s -> !s.dormant()).isPresent();
	}

	/**
	 * What comes out of a chest with this token: the skin itself, as the skins mod's menus show it (user, 2026-12-13).
	 * Show it {@code FIXED}: that is where the skins' models are centred. Empty for other items.
	 */
	public static Optional<ItemStack> shown(ItemStack stack) {
		Skins skins = MetacraftSkins.skins();
		return skins == null ? Optional.empty() : SkinToken.skinOf(stack).flatMap(skins::skin)
				.flatMap(skin -> skin.fit().map(fit -> {
					ItemStack look = new ItemStack(fit.icon());
					look.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(SkinFolder.NAMESPACE, skin.id()));
					return look;
				}));
	}

	/** The name of the token's skin in its colours; every token's own name is just "Skin Token". Empty for other items. */
	public static Optional<Component> name(ItemStack stack) {
		Skins skins = MetacraftSkins.skins();
		return skins == null ? Optional.empty() : SkinToken.skinOf(stack).flatMap(skins::skin).map(SkinSummary::styledName);
	}
}
