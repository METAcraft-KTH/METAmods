package se.metacraft.winter_dungeons.mc.util;

import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.util.ColourScheme;
import se.metacraft.winter_dungeons.core.util.ColourSchemes;
import se.metacraft.winter_dungeons.core.util.NameGradient;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.board.DifficultyLook;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;

/**
 * The one place player-facing text gets its colours (SPEC.md sections 9 and 13): a Dungeon's display name plus its
 * colour scheme turned into text colours (a name gradient is coloured per letter, optionally bold). Build messages from {@link #dungeonName()}, {@link #label} and
 * {@link #value}; difficulty colours ({@link DifficultyLook}) and status colours (red "Time's up", the red/bold
 * last minute) are deliberately not part of it.
 */
public record Look(String dungeon, TextColor name, TextColor label, TextColor value, NameGradient gradient, boolean bold) {
	/** The {@code default} scheme, for text that belongs to no Dungeon (admin command confirmations). */
	static final Look DEFAULT = of("", ColourSchemes.shipped().of(ColourSchemes.DEFAULT));

	/**
	 * The Dungeon's display name and its scheme from the current config (unknown schemes fall back to
	 * {@code default}). {@link #dungeon} is the name players see.
	 */
	public static Look of(Dungeon dungeon) {
		return of(dungeon.displayName(), schemes().of(dungeon.scheme()));
	}

	/** By Dungeon name; a Dungeon that no longer exists gets the {@code default} scheme and its plain name. */
	public static Look of(String dungeonName) {
		DungeonsServer state = DungeonsServer.current();
		if (state == null) {
			return of(dungeonName, ColourSchemes.shipped().of(ColourSchemes.DEFAULT));
		}
		return state.dungeons().get(dungeonName).map(Look::of)
				.orElseGet(() -> of(dungeonName, schemes().of(ColourSchemes.DEFAULT)));
	}

	private static ColourSchemes schemes() {
		DungeonsServer state = DungeonsServer.current();
		return state == null ? ColourSchemes.shipped() : state.config().schemes();
	}

	private static Look of(String dungeon, ColourScheme scheme) {
		return new Look(dungeon, colour(scheme.name()), colour(scheme.label()), colour(scheme.value()),
				scheme.gradient(), scheme.bold());
	}

	/** The config already refused invalid colours; anything unparsable still shows as white. */
	private static TextColor colour(String colour) {
		return TextColor.parseColor(colour).result().orElse(TextColor.WHITE);
	}

	/** The Dungeon's display name in the name colour (or gradient, bold if the scheme says so). */
	public MutableComponent dungeonName() {
		return name(dungeon);
	}

	/**
	 * Text in the name colour, or coloured per letter along the scheme's gradient; bold if the scheme says so.
	 * Wrapped in a style-less parent, so text appended afterwards doesn't inherit the bold.
	 */
	public MutableComponent name(String text) {
		MutableComponent styled;
		if (gradient == null) {
			styled = Component.literal(text).withColor(name);
		} else {
			styled = Component.empty();
			int[] codePoints = text.codePoints().toArray();
			java.util.List<Integer> colours = gradient.colours(text);
			for (int i = 0; i < codePoints.length; i++) {
				styled.append(Component.literal(Character.toString(codePoints[i])).withColor(colours.get(i)));
			}
		}
		if (bold) {
			styled.withStyle(style -> style.withBold(true));
		}
		return Component.empty().append(styled);
	}

	public MutableComponent label(String text) {
		return Component.literal(text).withColor(label);
	}

	public MutableComponent value(String text) {
		return Component.literal(text).withColor(value);
	}

	/** Wraps text (e.g. a translatable item name) in the value colour. */
	public MutableComponent value(Component text) {
		return Component.empty().withColor(value).append(text);
	}

	/** {@code [Dungeons] } in the label colour. */
	public MutableComponent prefix() {
		return label("[Dungeons] ");
	}

	/** {@code [Dungeons] <text>} */
	public MutableComponent message(String text) {
		return prefix().append(value(text));
	}
}
