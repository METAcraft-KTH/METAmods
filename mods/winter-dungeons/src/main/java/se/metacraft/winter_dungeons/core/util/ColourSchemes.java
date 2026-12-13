package se.metacraft.winter_dungeons.core.util;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The colour schemes from {@code config/dungeons.json}, by lower-case name. There is always a {@code default}
 * scheme, and an unknown name (a scheme removed from the config) falls back to it.
 */
public final class ColourSchemes {
	public static final String DEFAULT = "default";

	private final Map<String, ColourScheme> schemes;

	/** @param schemes by name; {@code default} is added from {@link #shipped()} if missing */
	public ColourSchemes(Map<String, ColourScheme> schemes) {
		Map<String, ColourScheme> copy = new LinkedHashMap<>();
		if (schemes.keySet().stream().noneMatch(DEFAULT::equalsIgnoreCase)) {
			copy.put(DEFAULT, new ColourScheme("gold", "gray", "white"));
		}
		schemes.forEach((name, scheme) -> copy.put(key(name), scheme));
		this.schemes = java.util.Collections.unmodifiableMap(copy);
	}

	/**
	 * {@code default} (gold/gray/white, the SPEC.md section 9 colours), {@code winter} (aqua/dark_aqua/white) and
	 * {@code christmas} (bold red-gold-green name gradient, pine green labels, white values).
	 */
	public static ColourSchemes shipped() {
		Map<String, ColourScheme> schemes = new LinkedHashMap<>();
		schemes.put(DEFAULT, new ColourScheme("gold", "gray", "white"));
		schemes.put("winter", new ColourScheme("aqua", "dark_aqua", "white"));
		schemes.put("christmas", ColourScheme.gradient(NameGradient.of(List.of("#E3262E", "#F5C542", "#2E9E44")), true,
				"#3FA34D", "white"));
		return new ColourSchemes(schemes);
	}

	/** The scheme of that name (ignoring case), or {@code default} if there is none. */
	public ColourScheme of(String name) {
		ColourScheme scheme = name == null ? null : schemes.get(key(name));
		return scheme != null ? scheme : schemes.get(DEFAULT);
	}

	public boolean has(String name) {
		return name != null && schemes.containsKey(key(name));
	}

	/** Scheme names in config order, {@code default} first unless the config lists it later. */
	public List<String> names() {
		return List.copyOf(schemes.keySet());
	}

	public Map<String, ColourScheme> all() {
		return schemes;
	}

	private static String key(String name) {
		return name.toLowerCase(Locale.ROOT);
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof ColourSchemes other && schemes.equals(other.schemes);
	}

	@Override
	public int hashCode() {
		return schemes.hashCode();
	}

	@Override
	public String toString() {
		return "ColourSchemes" + schemes;
	}
}
