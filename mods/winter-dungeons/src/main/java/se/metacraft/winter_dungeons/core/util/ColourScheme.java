package se.metacraft.winter_dungeons.core.util;

import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A Dungeon's text colours (SPEC.md section 13): Dungeon name, labels and values. Each colour is a Minecraft
 * colour name ({@code gold}, {@code dark_aqua}, ...) or {@code #RRGGBB}. Difficulty colours are not part of it.
 * The name may instead be a per-letter {@link NameGradient} (then {@link #name} is its first stop), and may be bold.
 *
 * @param gradient {@code null} for a single name colour
 */
public record ColourScheme(String name, String label, String value, NameGradient gradient, boolean bold) {
	/** The 16 named Minecraft text colours. */
	public static final Set<String> COLOUR_NAMES = Set.of("black", "dark_blue", "dark_green", "dark_aqua",
			"dark_red", "dark_purple", "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple",
			"yellow", "white");
	private static final Pattern HEX = Pattern.compile("#[0-9A-Fa-f]{6}");

	/** A plain scheme: one name colour, not bold. */
	public ColourScheme(String name, String label, String value) {
		this(name, label, value, null, false);
	}

	/** A scheme whose name is coloured per letter along {@code gradient}. */
	public static ColourScheme gradient(NameGradient gradient, boolean bold, String label, String value) {
		return new ColourScheme(gradient.hexStops().getFirst(), label, value, gradient, bold);
	}

	public Optional<NameGradient> nameGradient() {
		return Optional.ofNullable(gradient);
	}

	public static boolean isColour(String colour) {
		return colour != null && (COLOUR_NAMES.contains(colour) || HEX.matcher(colour).matches());
	}
}
