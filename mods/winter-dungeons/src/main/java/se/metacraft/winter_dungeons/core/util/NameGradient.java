package se.metacraft.winter_dungeons.core.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * A per-letter colour gradient for a Dungeon's name (SPEC.md section 13 "Gradient names"): 2+ {@code #RRGGBB} stops,
 * spread evenly from the first letter (first stop) to the last letter (last stop). Spaces don't use up a step; they
 * take the colour of the letter before them.
 */
public record NameGradient(List<Integer> stops) {
	private static final Pattern HEX = Pattern.compile("#[0-9A-Fa-f]{6}");

	public NameGradient {
		if (stops.size() < 2) {
			throw new IllegalArgumentException("a name gradient needs at least 2 colours");
		}
		stops = List.copyOf(stops);
	}

	/** @throws IllegalArgumentException (with the reason) if there are fewer than 2 stops or one isn't #RRGGBB */
	public static NameGradient of(List<String> hexStops) {
		List<Integer> stops = new ArrayList<>();
		for (String hex : hexStops) {
			if (hex == null || !HEX.matcher(hex).matches()) {
				throw new IllegalArgumentException("gradient colour \"" + hex + "\" is not #RRGGBB");
			}
			stops.add(Integer.parseInt(hex.substring(1), 16));
		}
		return new NameGradient(stops);
	}

	/** The stops as {@code #RRGGBB}, upper case (for writing the config). */
	public List<String> hexStops() {
		return stops.stream().map(rgb -> String.format("#%06X", rgb)).toList();
	}

	/** One {@code 0xRRGGBB} colour per code point of {@code text}. */
	public List<Integer> colours(String text) {
		int[] codePoints = text.codePoints().toArray();
		long letters = text.codePoints().filter(cp -> !Character.isWhitespace(cp)).count();
		List<Integer> colours = new ArrayList<>(codePoints.length);
		int letter = 0;
		Integer previous = null;
		for (int cp : codePoints) {
			if (Character.isWhitespace(cp)) {
				colours.add(previous != null ? previous : stops.getFirst());
				continue;
			}
			double t = letters <= 1 ? 0 : (double) letter / (letters - 1);
			previous = at(t);
			colours.add(previous);
			letter++;
		}
		return colours;
	}

	/** The colour at {@code t} in [0, 1] along the stops. */
	private int at(double t) {
		double position = t * (stops.size() - 1);
		int segment = Math.min((int) position, stops.size() - 2);
		double local = position - segment;
		int from = stops.get(segment);
		int to = stops.get(segment + 1);
		return channel(from, to, local, 16) | channel(from, to, local, 8) | channel(from, to, local, 0);
	}

	private static int channel(int from, int to, double t, int shift) {
		int a = (from >> shift) & 0xFF;
		int b = (to >> shift) & 0xFF;
		return (int) Math.round(a + (b - a) * t) << shift;
	}
}
