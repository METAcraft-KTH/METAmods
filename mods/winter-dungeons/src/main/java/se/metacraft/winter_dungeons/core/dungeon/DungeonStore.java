package se.metacraft.winter_dungeons.core.dungeon;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.room.Room;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Stores each Dungeon's setup as its own JSON file, {@code <dir>/<name>.json}
 * (the Minecraft layer passes {@code <world>/dungeons}). Files are hand-editable while the server is stopped.
 */
public final class DungeonStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().serializeNulls().create();

	private final Path dir;

	public DungeonStore(Path dir) {
		this.dir = dir;
	}

	/** Dungeons read from disk, plus one human-readable problem per file that couldn't be read. */
	public record LoadResult(List<Dungeon> dungeons, List<String> problems) {
	}

	public void save(Dungeon dungeon) {
		try {
			Files.createDirectories(dir);
			Path target = file(dungeon.name());
			Path temp = dir.resolve(dungeon.name() + ".json.tmp");
			Files.writeString(temp, GSON.toJson(DungeonJson.toJson(dungeon)), StandardCharsets.UTF_8);
			Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			throw new UncheckedIOException("Could not save Dungeon " + dungeon.name(), e);
		}
	}

	public void delete(String name) {
		try {
			Files.deleteIfExists(file(name));
			deleteTree(dir.resolve(name));
		} catch (IOException e) {
			throw new UncheckedIOException("Could not delete Dungeon " + name, e);
		}
	}

	/** The template of a Room's Variant, {@code <dir>/<dungeon>/<room>/<variant>.nbt}; it may not exist. */
	public Path variantFile(String dungeon, Room room, String variant) {
		return dir.resolve(dungeon).resolve(room.key()).resolve(variant.toLowerCase(Locale.ROOT) + ".nbt");
	}

	/**
	 * The Rails area as it was before any village stood there (SPEC.md section 18), {@code <dir>/<dungeon>/rails/ground_*.nbt},
	 * one per area; it may not exist yet.
	 */
	public Path villageGroundFile(String dungeon, BlockBox area) {
		String name = String.format(Locale.ROOT, "ground_%s_%d_%d_%d_%d_%d_%d.nbt",
				area.dimension().replaceAll("[^A-Za-z0-9_-]", "_"), area.minX(), area.minY(), area.minZ(), area.maxX(),
				area.maxY(), area.maxZ());
		return dir.resolve(dungeon).resolve(Room.RAILS.key()).resolve(name);
	}

	public void deleteVariant(String dungeon, Room room, String variant) {
		try {
			Files.deleteIfExists(variantFile(dungeon, room, variant));
		} catch (IOException e) {
			throw new UncheckedIOException("Could not delete Variant " + variant, e);
		}
	}

	/** All of a Room's templates. */
	public void deleteVariants(String dungeon, Room room) {
		try {
			deleteTree(dir.resolve(dungeon).resolve(room.key()));
		} catch (IOException e) {
			throw new UncheckedIOException("Could not delete the Variants of " + room.displayName(), e);
		}
	}

	private static void deleteTree(Path tree) throws IOException {
		if (!Files.isDirectory(tree)) {
			return;
		}
		try (Stream<Path> files = Files.walk(tree)) {
			for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
				Files.delete(file);
			}
		}
	}

	public LoadResult loadAll() {
		List<Dungeon> dungeons = new ArrayList<>();
		List<String> problems = new ArrayList<>();
		if (!Files.isDirectory(dir)) {
			return new LoadResult(dungeons, problems);
		}
		try (Stream<Path> files = Files.list(dir)) {
			for (Path file : files.filter(f -> f.getFileName().toString().endsWith(".json")).sorted().toList()) {
				try {
					JsonObject json = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), JsonObject.class);
					dungeons.add(DungeonJson.fromJson(json));
				} catch (RuntimeException | DungeonException | IOException e) {
					problems.add(file.getFileName() + ": " + e.getMessage());
				}
			}
		} catch (IOException e) {
			problems.add(dir + ": " + e.getMessage());
		}
		return new LoadResult(dungeons, problems);
	}

	private Path file(String name) {
		return dir.resolve(name + ".json");
	}
}
