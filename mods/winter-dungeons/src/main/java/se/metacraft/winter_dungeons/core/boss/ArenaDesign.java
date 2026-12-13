package se.metacraft.winter_dungeons.core.boss;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.geometry.Side;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * The Boss arena (SPEC.md section 18), as {@code tools/arena/convert.py} cut it out of the user's schematic:
 * {@code /dungeons/arena/arena.json} next to its structure template. Positions are feet, in the template's coordinates.
 *
 * @param porchSide the side its entrance porch leads out to
 * @param porch     the outer end of the porch, where one comes in
 * @param middle    the middle of its floor, where the Boss stands
 * @param waitingMin the porch and the corridor behind it, closed towards the ring: the party gathers here
 * @param landing   where the party is put down in the ring after the cut scene, looking {@code landingFacing}
 */
public record ArenaDesign(String template, int sizeX, int sizeY, int sizeZ, Side porchSide, Cell porch, Cell middle,
		Cell waitingMin, Cell waitingMax, Cell landing, Side landingFacing) {
	public static final String FOLDER = "/dungeons/arena/";
	private static ArenaDesign bundled;

	/** The one in the mod. */
	public static synchronized ArenaDesign bundled() {
		if (bundled == null) {
			try (InputStream in = Objects.requireNonNull(ArenaDesign.class.getResourceAsStream(FOLDER + "arena.json"),
					"arena.json is missing")) {
				bundled = parse(new InputStreamReader(in, StandardCharsets.UTF_8));
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		return bundled;
	}

	static ArenaDesign parse(Reader reader) {
		JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
		JsonArray size = json.getAsJsonArray("size");
		JsonObject porch = json.getAsJsonObject("porch");
		return new ArenaDesign(json.get("template").getAsString(), size.get(0).getAsInt(), size.get(1).getAsInt(),
				size.get(2).getAsInt(), Side.fromKey(porch.get("side").getAsString()).orElseThrow(),
				cell(porch.getAsJsonArray("at")), cell(json.getAsJsonArray("middle")),
				cell(json.getAsJsonObject("waiting").getAsJsonArray("min")),
				cell(json.getAsJsonObject("waiting").getAsJsonArray("max")),
				cell(json.getAsJsonObject("landing").getAsJsonArray("at")),
				Side.fromKey(json.getAsJsonObject("landing").get("facing").getAsString()).orElseThrow());
	}

	private static Cell cell(JsonArray at) {
		return new Cell(at.get(0).getAsInt(), at.get(1).getAsInt(), at.get(2).getAsInt());
	}
}
