package se.metacraft.winter_dungeons.core.jigsaw;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** What {@code tools/jigsaw/Cut.java} made is complete; catches pictures replaced by hand. */
class JigsawAssetsTest {
	private static final Path RESOURCES = Path.of("src/main/resources");

	@Test
	void everyPictureHasAllItsTiles() throws Exception {
		JigsawPictures pictures = JigsawPictures.fromJson(Files.readString(RESOURCES.resolve("jigsaws.json")));

		List<String> missing = new ArrayList<>();
		pictures.small().forEach(picture -> check(picture, 16, missing));
		pictures.finalJigsaw().forEach(picture -> check(picture, 25, missing));
		assertEquals(List.of(), missing, "run tools/jigsaw/Cut.java");
	}

	private static void check(String picture, int tiles, List<String> missing) {
		for (int tile = 0; tile < tiles; tile++) {
			for (String file : List.of("items/jigsaw/%s/%s.json", "models/item/jigsaw/%s/%s.json",
					"textures/item/jigsaw/%s/%s.png")) {
				Path path = RESOURCES.resolve("assets/dungeons").resolve(file.formatted(picture, tile));
				if (!Files.isRegularFile(path)) {
					missing.add(path.toString());
				}
			}
		}
	}
}
