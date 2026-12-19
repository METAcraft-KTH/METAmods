package se.metacraft.winter_dungeons.core.maze;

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
 * The pieces the maze is put together from (SPEC.md section 16, Room 4), as {@code tools/maze/convert.py} cut them out
 * of the user's schematic: {@code /dungeons/maze/pieces.json} next to a structure template per piece.
 *
 * <p>Heights count from "maze y" 0, one below the floor's blocks: feet stand at y 2. Pieces are 9 × 9 per cell and lie
 * {@link #pitch} apart; between them are the grid's seams, which are doorways.
 *
 * @param gridCells cells along each side of the grid
 * @param snowFrom  the first column of the snow section; the ones before are gingerbread
 */
public record MazeDesign(int pitch, int cell, int height, int gridCells, int snowFrom, String gridTemplate,
		List<Piece> pieces, Globe globe) {
	public static final String FOLDER = "/dungeons/maze/";
	private static MazeDesign bundled;

	public enum Section {
		GINGERBREAD, SNOW, BOTH
	}

	public enum Kind {
		HALL, CORNER, T, CROSS, DEAD_END, ROOM, EXIT, CONNECTION
	}

	/** A way out of a piece: the side of one of its cells. */
	public record Opening(int cellX, int cellZ, Side side) {
	}

	/**
	 * Where one can stand in a cell of a piece, nearest its middle (feet; piece coordinates, maze y).
	 *
	 * @param wide whether 3 × 3 × 3 blocks around it are free, for mobs
	 */
	public record Spot(int cellX, int cellZ, int x, int y, int z, boolean wide) {
	}

	/** Inclusive, in a template's coordinates. */
	public record LocalBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
	}

	/** @param door the exit's door and the side it is in; only exits have one */
	public record Piece(String id, Section section, Kind kind, int cellsX, int cellsZ, List<Opening> openings,
			List<Spot> spots, Optional<Door> door) {
		public Piece {
			openings = List.copyOf(openings);
			spots = List.copyOf(spots);
		}

		/** In blocks. */
		public int sizeX(int pitch) {
			return cellsX * pitch - 1;
		}

		public int sizeZ(int pitch) {
			return cellsZ * pitch - 1;
		}
	}

	public record Door(Side side, LocalBox box) {
	}

	/**
	 * The starter room. {@code mazeY} is the maze y of its template's lowest layer.
	 *
	 * @param doors one on each of two sides; the one facing the grid leads into it
	 * @param tree  the after tree: its blocks other than air are placed over the before tree, at {@code treeAt}
	 */
	public record Globe(String template, int sizeX, int sizeY, int sizeZ, int mazeY, List<GlobeDoor> doors,
			String tree, int treeX, int treeY, int treeZ, int treeSizeX, int treeSizeY, int treeSizeZ) {
	}

	/** A door of the globe, in its template's coordinates (the door block where feet go). */
	public record GlobeDoor(Side side, int x, int y, int z) {
	}

	/** The one in the mod. */
	public static synchronized MazeDesign bundled() {
		if (bundled == null) {
			try (InputStream in = Objects.requireNonNull(MazeDesign.class.getResourceAsStream(FOLDER + "pieces.json"),
					"pieces.json is missing")) {
				bundled = parse(new InputStreamReader(in, StandardCharsets.UTF_8));
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		return bundled;
	}

	static MazeDesign parse(Reader reader) {
		JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
		JsonObject grid = json.getAsJsonObject("grid");
		List<Piece> pieces = new ArrayList<>();
		for (JsonElement e : json.getAsJsonArray("pieces")) {
			JsonObject p = e.getAsJsonObject();
			List<Opening> openings = new ArrayList<>();
			for (JsonElement o : p.getAsJsonArray("openings")) {
				JsonArray a = o.getAsJsonArray();
				openings.add(new Opening(a.get(0).getAsInt(), a.get(1).getAsInt(), side(a.get(2).getAsString())));
			}
			List<Spot> spots = new ArrayList<>();
			for (JsonElement s : p.getAsJsonArray("spots")) {
				JsonObject spot = s.getAsJsonObject();
				JsonArray cell = spot.getAsJsonArray("cell");
				JsonArray at = spot.getAsJsonArray("at");
				spots.add(new Spot(cell.get(0).getAsInt(), cell.get(1).getAsInt(), at.get(0).getAsInt(), at.get(1).getAsInt(),
						at.get(2).getAsInt(), spot.get("wide").getAsBoolean()));
			}
			Optional<Door> door = Optional.ofNullable(p.getAsJsonObject("door")).map(d -> {
				JsonArray b = d.getAsJsonArray("box");
				return new Door(side(d.get("side").getAsString()), new LocalBox(b.get(0).getAsInt(), b.get(1).getAsInt(),
						b.get(2).getAsInt(), b.get(3).getAsInt(), b.get(4).getAsInt(), b.get(5).getAsInt()));
			});
			JsonArray cells = p.getAsJsonArray("cells");
			pieces.add(new Piece(p.get("id").getAsString(), Section.valueOf(upper(p.get("section").getAsString())),
					Kind.valueOf(upper(p.get("kind").getAsString())), cells.get(0).getAsInt(), cells.get(1).getAsInt(),
					openings, spots, door));
		}
		JsonObject g = json.getAsJsonObject("globe");
		JsonArray size = g.getAsJsonArray("size");
		List<GlobeDoor> doors = new ArrayList<>();
		for (JsonElement e : g.getAsJsonArray("doors")) {
			JsonObject d = e.getAsJsonObject();
			JsonArray at = d.getAsJsonArray("at");
			doors.add(new GlobeDoor(side(d.get("side").getAsString()), at.get(0).getAsInt(), at.get(1).getAsInt(),
					at.get(2).getAsInt()));
		}
		JsonObject tree = g.getAsJsonObject("tree");
		JsonArray treeAt = tree.getAsJsonArray("at");
		JsonArray treeSize = tree.getAsJsonArray("size");
		Globe globe = new Globe(g.get("template").getAsString(), size.get(0).getAsInt(), size.get(1).getAsInt(),
				size.get(2).getAsInt(), g.get("mazeY").getAsInt(), List.copyOf(doors), tree.get("template").getAsString(),
				treeAt.get(0).getAsInt(), treeAt.get(1).getAsInt(), treeAt.get(2).getAsInt(), treeSize.get(0).getAsInt(),
				treeSize.get(1).getAsInt(), treeSize.get(2).getAsInt());
		return new MazeDesign(json.get("pitch").getAsInt(), json.get("cell").getAsInt(), json.get("height").getAsInt(),
				grid.get("cells").getAsInt(), grid.get("snowFrom").getAsInt(), grid.get("template").getAsString(),
				List.copyOf(pieces), globe);
	}

	private static Side side(String key) {
		return Side.fromKey(key).orElseThrow(() -> new IllegalArgumentException("no side " + key));
	}

	private static String upper(String key) {
		return key.toUpperCase(Locale.ROOT);
	}

	public Section section(int column) {
		return column < snowFrom ? Section.GINGERBREAD : Section.SNOW;
	}

	public List<Piece> pieces(Section section, Kind kind) {
		return pieces.stream().filter(p -> p.section() == section && p.kind() == kind).toList();
	}

	public List<Piece> pieces(Kind kind) {
		return pieces.stream().filter(p -> p.kind() == kind).toList();
	}

	/** The grid's side, in blocks: the seams round it included. */
	public int gridSize() {
		return gridCells * pitch + 1;
	}
}
