package se.metacraft.winter_dungeons.core.village;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import se.metacraft.winter_dungeons.core.geometry.Side;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * The pieces the village of Room 1 is put together from (SPEC.md section 18), as {@code tools/village/convert.py} cut
 * them out of the user's schematic: {@code /dungeons/village/village.json} next to a structure template per piece.
 *
 * @param ground the template y of the ground (a piece's pad); below it are foundations
 */
public record VillageDesign(int ground, List<Piece> pieces) {
	public static final String FOLDER = "/dungeons/village/";
	private static VillageDesign bundled;

	public enum Type {
		HOUSE, AMBIENCE, LIGHT
	}

	/**
	 * @param name  what the user called it; variants of one piece share it
	 * @param front the side its way in is on (houses), in the template; it faces a street
	 */
	public record Piece(String id, String name, Type type, int sizeX, int sizeY, int sizeZ, Optional<Side> front) {
	}

	public VillageDesign {
		pieces = List.copyOf(pieces);
	}

	/** The one in the mod. */
	public static synchronized VillageDesign bundled() {
		if (bundled == null) {
			try (InputStream in = Objects.requireNonNull(VillageDesign.class.getResourceAsStream(FOLDER + "village.json"),
					"village.json is missing")) {
				bundled = parse(new InputStreamReader(in, StandardCharsets.UTF_8));
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		return bundled;
	}

	static VillageDesign parse(Reader reader) {
		JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
		List<Piece> pieces = new ArrayList<>();
		for (JsonElement e : json.getAsJsonArray("pieces")) {
			JsonObject p = e.getAsJsonObject();
			JsonArray size = p.getAsJsonArray("size");
			pieces.add(new Piece(p.get("id").getAsString(), p.get("name").getAsString(),
					Type.valueOf(p.get("type").getAsString().toUpperCase(Locale.ROOT)), size.get(0).getAsInt(),
					size.get(1).getAsInt(), size.get(2).getAsInt(),
					p.has("front") ? Side.fromKey(p.get("front").getAsString()) : Optional.empty()));
		}
		return new VillageDesign(json.get("ground").getAsInt(), pieces);
	}

	public List<Piece> pieces(Type type) {
		return pieces.stream().filter(p -> p.type() == type).toList();
	}
}
