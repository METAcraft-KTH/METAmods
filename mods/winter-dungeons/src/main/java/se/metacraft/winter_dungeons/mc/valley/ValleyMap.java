package se.metacraft.winter_dungeons.mc.valley;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import se.metacraft.winter_dungeons.mc.DungeonsMod;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * The Dungeon's own dimension (SPEC.md section 18): {@code dungeons:snowy_valley}, defined in
 * {@code data/dungeons/dimension/}, with the user's Snowy Valley map in it. The map comes with the mod and is unpacked
 * into the world once, before the dimension loads; after that the world's copy is used and never overwritten.
 */
public final class ValleyMap {
	static final String DIMENSION = "dungeons:snowy_valley";
	private static final String MAP = "/dungeons/valley/map.zip";

	private ValleyMap() {
	}

	/** Midnight on the valley's clock (as {@code /time set midnight}). */
	private static final long MIDNIGHT = 18000;

	/**
	 * Always midnight there (user, 2026-12-11): the valley has a clock of its own ({@code data/dungeons/world_clock/},
	 * with the overworld's day and moon timelines on it), stopped at midnight.
	 */
	public static void stopClock(MinecraftServer server) {
		var clocks = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_CLOCK);
		var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.WORLD_CLOCK,
				net.minecraft.resources.Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, "snowy_valley"));
		clocks.get(key).ifPresentOrElse(clock -> {
			server.clockManager().setTotalTicks(clock, MIDNIGHT);
			server.clockManager().setPaused(clock, true);
		}, () -> DungeonsMod.LOGGER.error("The valley's clock {} is missing", key));
	}

	/** Whether this is the Dungeon's own dimension. */
	public static boolean isValley(net.minecraft.world.level.Level level) {
		return DIMENSION.equals(level.dimension().identifier().toString());
	}

	/** At server start, before the worlds load. */
	public static void install(MinecraftServer server) {
		Path folder = server.getWorldPath(LevelResource.ROOT).resolve("dimensions").resolve("dungeons")
				.resolve("snowy_valley");
		if (Files.isDirectory(folder.resolve("region"))) {
			return;
		}
		try (InputStream in = ValleyMap.class.getResourceAsStream(MAP)) {
			if (in == null) {
				DungeonsMod.LOGGER.error("The Snowy Valley map {} is missing from the mod", MAP);
				return;
			}
			// Unpacked beside it first: a half-unpacked map would never be unpacked again.
			Path unpacking = folder.resolveSibling("snowy_valley.unpacking");
			delete(unpacking);
			int files = unpack(in, unpacking);
			Files.createDirectories(folder);
			try (var parts = Files.list(unpacking)) {
				// The region folder last: it tells that the map is there.
				for (Path part : parts.sorted(java.util.Comparator.comparing(
						(Path part) -> part.getFileName().toString().equals("region"))).toList()) {
					delete(folder.resolve(part.getFileName().toString()));
					Files.move(part, folder.resolve(part.getFileName().toString()));
				}
			}
			delete(unpacking);
			DungeonsMod.LOGGER.info("Snowy Valley map unpacked into {} ({} file(s))", folder, files);
		} catch (IOException e) {
			DungeonsMod.LOGGER.error("Can't unpack the Snowy Valley map into {}", folder, e);
		}
	}

	private static void delete(Path path) throws IOException {
		if (!Files.exists(path)) {
			return;
		}
		try (var all = Files.walk(path)) {
			for (Path p : all.sorted(java.util.Comparator.reverseOrder()).toList()) {
				Files.delete(p);
			}
		}
	}

	private static int unpack(InputStream in, Path folder) throws IOException {
		Path root = folder.toAbsolutePath().normalize();
		int files = 0;
		try (ZipInputStream zip = new ZipInputStream(in)) {
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				Path target = root.resolve(entry.getName()).normalize();
				if (!target.startsWith(root)) {
					throw new IOException("bad entry " + entry.getName());
				}
				if (entry.isDirectory()) {
					Files.createDirectories(target);
					continue;
				}
				Files.createDirectories(target.getParent());
				Files.copy(zip, target);
				files++;
			}
		}
		return files;
	}
}
