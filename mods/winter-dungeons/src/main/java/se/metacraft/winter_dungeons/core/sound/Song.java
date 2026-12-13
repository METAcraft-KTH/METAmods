package se.metacraft.winter_dungeons.core.sound;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A note block song (SPEC.md section 18): voices of notes on a grid of steps, played in a loop. Read from a small text
 * format (files in {@code /dungeons/music/}):
 *
 * <pre>
 * ticks 4                          # game ticks per step
 * voice melody harp 1.0            # name, note block instrument, volume; "loop" at the end repeats it to the end
 * B4 . F#4 . | B4 . . .            # a note, a chord (C4+E4), "x" (a drum hit) or "." per step; "|" is ignored
 * echo melody bell 0.3 2 1         # the voice again: instrument, volume, steps later, octaves higher
 * </pre>
 * Notes outside an instrument's two octaves are moved into them by whole octaves.
 */
public record Song(int ticksPerStep, int steps, List<List<Note>> notes) {
	/** The lowest note of each instrument (MIDI), as note blocks play it with no clicks. */
	public static final Map<String, Integer> INSTRUMENTS = Map.ofEntries(Map.entry("harp", 54), Map.entry("bass", 30),
			Map.entry("basedrum", 54), Map.entry("snare", 54), Map.entry("hat", 54), Map.entry("bell", 78),
			Map.entry("flute", 66), Map.entry("chime", 78), Map.entry("guitar", 42), Map.entry("xylophone", 78),
			Map.entry("iron_xylophone", 54), Map.entry("cow_bell", 66), Map.entry("didgeridoo", 30), Map.entry("bit", 54),
			Map.entry("banjo", 54), Map.entry("pling", 54));
	private static final int RANGE = 24;
	private static final String REST = ".";
	private static final String HIT = "x";

	/** One note: which instrument, the pitch to play it at (0.5 to 2) and how loud. */
	public record Note(String instrument, float pitch, float volume) {
	}

	private record Voice(String instrument, float volume, boolean loop, List<String> tokens) {
	}

	public Song {
		notes = notes.stream().map(List::copyOf).toList();
	}

	/** What sounds at this step (from 0, looped). */
	public List<Note> at(int step) {
		return notes.get(Math.floorMod(step, steps));
	}

	public static Song parse(Reader reader) {
		int ticks = 4;
		Map<String, Voice> voices = new java.util.LinkedHashMap<>();
		List<String[]> echoes = new ArrayList<>();
		Voice current = null;
		try (BufferedReader in = new BufferedReader(reader)) {
			for (String raw = in.readLine(); raw != null; raw = in.readLine()) {
				String line = raw.replaceFirst("(^|\\s)#.*$", ""); // a comment starts a word; F#4 is a note
				String[] words = line.trim().split("\\s+");
				if (words.length == 0 || words[0].isEmpty()) {
					continue;
				}
				switch (words[0]) {
					case "ticks" -> ticks = Integer.parseInt(words[1]);
					case "voice" -> {
						current = new Voice(instrument(words[2]), Float.parseFloat(words[3]),
								words.length > 4 && words[4].equals("loop"), new ArrayList<>());
						voices.put(words[1], current);
					}
					case "echo" -> echoes.add(words);
					default -> {
						if (current == null) {
							throw new IllegalArgumentException("notes before any voice: " + raw);
						}
						Arrays.stream(words).filter(w -> !w.equals("|")).forEach(current.tokens()::add);
					}
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		int steps = voices.values().stream().filter(v -> !v.loop()).mapToInt(v -> v.tokens().size()).max()
				.orElse(voices.values().stream().mapToInt(v -> v.tokens().size()).max().orElse(1));
		List<List<Note>> grid = new ArrayList<>();
		for (int i = 0; i < steps; i++) {
			grid.add(new ArrayList<>());
		}
		for (Voice voice : voices.values()) {
			add(grid, voice.instrument(), voice.volume(), filled(voice, steps), 0, 0);
		}
		for (String[] echo : echoes) {
			Voice source = voices.get(echo[1]);
			if (source == null) {
				throw new IllegalArgumentException("echo of no voice " + echo[1]);
			}
			add(grid, instrument(echo[2]), Float.parseFloat(echo[3]), filled(source, steps), Integer.parseInt(echo[4]),
					Integer.parseInt(echo[5]));
		}
		return new Song(ticks, steps, grid);
	}

	private static String instrument(String name) {
		String key = name.toLowerCase(Locale.ROOT);
		if (!INSTRUMENTS.containsKey(key)) {
			throw new IllegalArgumentException("no note block instrument " + name);
		}
		return key;
	}

	private static List<String> filled(Voice voice, int steps) {
		List<String> tokens = new ArrayList<>();
		for (int i = 0; i < steps; i++) {
			tokens.add(i < voice.tokens().size() ? voice.tokens().get(i)
					: voice.loop() && !voice.tokens().isEmpty() ? voice.tokens().get(i % voice.tokens().size()) : REST);
		}
		return tokens;
	}

	private static void add(List<List<Note>> grid, String instrument, float volume, List<String> tokens, int delay,
			int octaves) {
		for (int i = 0; i < tokens.size(); i++) {
			String token = tokens.get(i);
			if (token.equals(REST)) {
				continue;
			}
			List<Note> at = grid.get((i + delay) % grid.size());
			for (String note : token.split("\\+")) {
				int midi = note.equals(HIT) ? INSTRUMENTS.get(instrument) + RANGE / 2 : midi(note) + 12 * octaves;
				at.add(new Note(instrument, pitch(instrument, midi), volume));
			}
		}
	}

	/** {@code C#4} = 61; middle C (C4) is 60. */
	static int midi(String note) {
		int pc = switch (Character.toUpperCase(note.charAt(0))) {
			case 'C' -> 0;
			case 'D' -> 2;
			case 'E' -> 4;
			case 'F' -> 5;
			case 'G' -> 7;
			case 'A' -> 9;
			case 'B' -> 11;
			default -> throw new IllegalArgumentException("no note " + note);
		};
		int i = 1;
		if (note.length() > 2 && (note.charAt(1) == '#' || note.charAt(1) == 'b')) {
			pc += note.charAt(1) == '#' ? 1 : -1;
			i = 2;
		}
		return 12 * (Integer.parseInt(note.substring(i)) + 1) + pc;
	}

	/** The pitch a note block of the instrument plays this note at, moved into its two octaves. */
	static float pitch(String instrument, int midi) {
		int n = midi - INSTRUMENTS.get(instrument);
		while (n < 0) {
			n += 12;
		}
		while (n > RANGE) {
			n -= 12;
		}
		return (float) Math.pow(2, (n - 12) / 12.0);
	}
}
