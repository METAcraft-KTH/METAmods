package se.metacraft.winter_dungeons.core.jigsaw;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The jigsaw pictures in the resource pack, by name; written by {@code tools/jigsaw}.
 *
 * @param small       those cut for the 4×4 jigsaws
 * @param finalJigsaw those cut for the 5×5
 */
public record JigsawPictures(List<String> small, List<String> finalJigsaw) {
	public JigsawPictures {
		small = List.copyOf(small);
		finalJigsaw = List.copyOf(finalJigsaw);
		Set<String> all = new HashSet<>(small);
		all.addAll(finalJigsaw);
		if (small.size() < JigsawRun.SMALL_JIGSAWS || finalJigsaw.isEmpty() || all.size() < small.size() + finalJigsaw.size()) {
			throw new IllegalArgumentException("At least " + JigsawRun.SMALL_JIGSAWS
					+ " pictures for 4x4 and one for 5x5 are needed, all with different names; there are " + small + " and " + finalJigsaw);
		}
	}

	/** {@code {"4x4": [...], "5x5": [...]}}. */
	public static JigsawPictures fromJson(String text) {
		JsonObject json = new Gson().fromJson(text, JsonObject.class);
		return new JigsawPictures(names(json, "4x4"), names(json, "5x5"));
	}

	private static List<String> names(JsonObject json, String key) {
		return json.getAsJsonArray(key).asList().stream().map(JsonElement::getAsString).toList();
	}
}
