import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.imageio.ImageIO;

/**
 * Cuts the jigsaw pictures into tiles for the resource pack (SPEC.md section 16).
 *
 * <p>Usage, from the project folder:
 * <pre>  java tools/jigsaw/Cut.java</pre>
 *
 * <ol>
 * <li>Put square PNGs into tools/jigsaw/pictures/4x4 (at least three) and tools/jigsaw/pictures/5x5 (at least one), and
 * delete those you don't want. All names must differ. 512 px (4x4) or 640 px (5x5) and more look best.</li>
 * <li>Run this. It replaces everything it made before.</li>
 * <li>Build the mod again and restart the server.</li>
 * </ol>
 *
 * Makes assets/dungeons/{textures/item,models/item,items}/jigsaw/... (one per tile, 0 = top left, row by row) and the
 * list of pictures, jigsaws.json. Only needs a JDK (17 or newer).
 */
public class Cut {
	/** Pixels per tile. */
	private static final int TILE = 128;
	/** Tiles whose pixels differ less than this on average (0 to 255) look the same to players. */
	private static final double SAME = 4;
	private static final Path PICTURES = Path.of("tools/jigsaw/pictures");
	private static final Path RESOURCES = Path.of("src/main/resources");
	private static final Path PACK = RESOURCES.resolve("assets/dungeons");

	private record Picture(String name, int size, BufferedImage image) {
	}

	public static void main(String[] args) throws IOException {
		System.setProperty("java.awt.headless", "true");
		if (!Files.isDirectory(RESOURCES)) {
			throw fail("Run this from the project folder");
		}
		Set<String> names = new HashSet<>();
		List<Picture> small = read(4, 3, names);
		List<Picture> big = read(5, 1, names);
		// Everything is checked before anything is replaced.
		for (String folder : List.of("textures/item/jigsaw", "models/item/jigsaw", "items/jigsaw")) {
			delete(PACK.resolve(folder));
		}
		writeShared();
		for (Picture picture : Stream.concat(small.stream(), big.stream()).toList()) {
			cut(picture);
		}
		write(RESOURCES.resolve("jigsaws.json"), "{\"4x4\":" + list(small) + ",\"5x5\":" + list(big) + "}\n");
	}

	private static List<Picture> read(int size, int least, Set<String> names) throws IOException {
		Path folder = PICTURES.resolve(size + "x" + size);
		List<Path> files = List.of();
		if (Files.isDirectory(folder)) {
			try (Stream<Path> all = Files.list(folder)) {
				files = all.filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png")).sorted().toList();
			}
		}
		if (files.size() < least) {
			throw fail(folder + " needs at least " + least + " PNG(s)");
		}
		List<Picture> pictures = new ArrayList<>();
		for (Path file : files) {
			String fileName = file.getFileName().toString();
			String name = fileName.substring(0, fileName.length() - 4).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");
			if (!names.add(name)) {
				throw fail(file + ": another picture is called " + name + " too; rename one");
			}
			BufferedImage image = ImageIO.read(file.toFile());
			if (image == null) {
				throw fail(file + " isn't a PNG that can be read");
			}
			if (image.getWidth() != image.getHeight()) {
				throw fail(file + " isn't square (" + image.getWidth() + " x " + image.getHeight() + ")");
			}
			pictures.add(new Picture(name, size, image));
		}
		return pictures;
	}

	private static void cut(Picture picture) throws IOException {
		int size = picture.size();
		BufferedImage whole = scaled(picture.image(), size * TILE);
		List<BufferedImage> tiles = new ArrayList<>();
		for (int i = 0; i < size * size; i++) {
			BufferedImage tile = new BufferedImage(TILE, TILE, BufferedImage.TYPE_INT_RGB);
			tile.createGraphics().drawImage(whole, -(i % size) * TILE, -(i / size) * TILE, null);
			for (int other = 0; other < i; other++) {
				if (difference(tile, tiles.get(other)) < SAME) {
					System.out.println("WARNING: tiles " + other + " and " + i + " of " + picture.name()
							+ " look the same; players can't tell which goes where");
				}
			}
			tiles.add(tile);
			String path = "jigsaw/" + picture.name() + "/" + i;
			Path png = PACK.resolve("textures/item/" + path + ".png");
			Files.createDirectories(png.getParent());
			ImageIO.write(tile, "png", png.toFile());
			write(PACK.resolve("models/item/" + path + ".json"), "{\"parent\":\"dungeons:item/jigsaw/tile\",\"textures\":"
					+ "{\"0\":\"dungeons:item/" + path + "\"}}\n");
			write(PACK.resolve("items/" + path + ".json"), "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"dungeons:item/"
					+ path + "\",\"tints\":[{\"type\":\"minecraft:custom_model_data\",\"index\":0,\"default\":16777215}]}}\n");
		}
		System.out.println(picture.name() + ": " + size + " x " + size + " tiles");
	}

	/** The plate all tiles share: the picture on its north side, which item displays turn to their front. */
	private static void writeShared() throws IOException {
		BufferedImage back = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
		for (int x = 0; x < 16; x++) {
			for (int y = 0; y < 16; y++) {
				int shade = (x * 5 + y * 3 + x * y) % 4 * 4;
				back.setRGB(x, y, new Color(92 + shade, 64 + shade, 38 + shade).getRGB());
			}
		}
		Path png = PACK.resolve("textures/item/jigsaw/back.png");
		Files.createDirectories(png.getParent());
		ImageIO.write(back, "png", png.toFile());
		String side = Stream.of("east", "south", "west", "up", "down")
				.map(face -> "\"" + face + "\":{\"uv\":[0,0,16,16],\"texture\":\"#back\",\"tintindex\":0}")
				.collect(Collectors.joining(","));
		write(PACK.resolve("models/item/jigsaw/tile.json"), "{\"textures\":{\"back\":\"dungeons:item/jigsaw/back\","
				+ "\"particle\":\"#back\"},\"elements\":[{\"from\":[0,0,7.5],\"to\":[16,16,8.5],\"faces\":{"
				+ "\"north\":{\"uv\":[0,0,16,16],\"texture\":\"#0\",\"tintindex\":0}," + side + "}}]}\n");
	}

	/** Halved until it is nearly small enough, so that no pixels are skipped. Transparent parts become white. */
	private static BufferedImage scaled(BufferedImage image, int side) {
		BufferedImage now = image;
		int next = image.getWidth();
		do {
			next = next / 2 > side ? next / 2 : side;
			BufferedImage smaller = new BufferedImage(next, next, BufferedImage.TYPE_INT_RGB);
			Graphics2D g = smaller.createGraphics();
			g.setColor(Color.WHITE);
			g.fillRect(0, 0, next, next);
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.drawImage(now, 0, 0, next, next, null);
			g.dispose();
			now = smaller;
		} while (next != side);
		return now;
	}

	private static double difference(BufferedImage a, BufferedImage b) {
		long sum = 0;
		for (int x = 0; x < TILE; x++) {
			for (int y = 0; y < TILE; y++) {
				int p = a.getRGB(x, y);
				int q = b.getRGB(x, y);
				for (int shift = 0; shift < 24; shift += 8) {
					sum += Math.abs((p >> shift & 255) - (q >> shift & 255));
				}
			}
		}
		return sum / (3.0 * TILE * TILE);
	}

	private static String list(List<Picture> pictures) {
		return pictures.stream().map(p -> "\"" + p.name() + "\"").collect(Collectors.joining(",", "[", "]"));
	}

	private static void write(Path file, String text) throws IOException {
		Files.createDirectories(file.getParent());
		Files.writeString(file, text);
	}

	private static void delete(Path folder) throws IOException {
		if (Files.isDirectory(folder)) {
			try (Stream<Path> all = Files.walk(folder)) {
				for (Path path : all.sorted((a, b) -> b.compareTo(a)).toList()) {
					Files.delete(path);
				}
			}
		}
	}

	private static RuntimeException fail(String message) {
		System.err.println(message);
		System.exit(1);
		return new IllegalStateException(message);
	}
}
