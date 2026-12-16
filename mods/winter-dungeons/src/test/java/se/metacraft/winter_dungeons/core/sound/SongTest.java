package se.metacraft.winter_dungeons.core.sound;

import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The note block music (SPEC.md section 18). */
class SongTest {
	@Test
	void notesBecomeNoteBlockPitches() {
		assertEquals(60, Song.midi("C4"));
		assertEquals(61, Song.midi("C#4"));
		assertEquals(70, Song.midi("Bb4"));
		assertEquals(1.0f, Song.pitch("harp", 66), 1e-6); // F#4: the harp's middle
		assertEquals(0.5f, Song.pitch("harp", 54), 1e-6); // F#3: its lowest
		assertEquals(2.0f, Song.pitch("harp", 78), 1e-6); // F#5: its highest
		assertEquals(Song.pitch("harp", 78), Song.pitch("harp", 90), 1e-6, "out of range: moved by octaves");
		assertEquals(Song.pitch("harp", 54), Song.pitch("harp", 42), 1e-6);
		assertEquals(1.0f, Song.pitch("bass", 42), 1e-6); // two octaves lower
	}

	@Test
	void voicesEchoesAndLoopsMakeOneGrid() {
		Song song = Song.parse(new StringReader("""
				ticks 3
				voice a harp 1.0
				F#4 . | C4+E4 .   # a chord on step 2
				voice b hat 0.5 loop
				x .
				echo a bell 0.25 1 1
				"""));

		assertEquals(3, song.ticksPerStep());
		assertEquals(4, song.steps());
		assertEquals(List.of(new Song.Note("harp", 1f, 1f), new Song.Note("hat", 1f, 0.5f)), song.at(0));
		assertEquals(List.of(new Song.Note("bell", Song.pitch("bell", 78), 0.25f)), song.at(1));
		assertEquals(3, song.at(2).size()); // chord of two and the hat
		assertEquals(song.at(0), song.at(4), "it loops");
	}

	@Test
	void theFourSongsAreThere() throws Exception {
		for (String part : List.of("village", "castle", "maze", "boss")) {
			try (var in = Song.class.getResourceAsStream("/dungeons/music/" + part + ".txt")) {
				assertNotNull(in, part);
				Song song = Song.parse(new InputStreamReader(in, StandardCharsets.UTF_8));
				assertTrue(song.steps() >= 48, part + " is " + song.steps() + " steps");
				long sounding = java.util.stream.IntStream.range(0, song.steps()).filter(i -> !song.at(i).isEmpty()).count();
				assertTrue(sounding > song.steps() / 2, part);
			}
		}
	}
}
