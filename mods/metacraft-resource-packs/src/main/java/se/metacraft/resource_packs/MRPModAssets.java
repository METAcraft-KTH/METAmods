package se.metacraft.resource_packs;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JavaOps;
import com.mojang.serialization.JsonOps;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import org.apache.commons.lang3.mutable.MutableBoolean;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class MRPModAssets {

	private static final Gson GSON = new GsonBuilder().create();

	private static final Map<String, PotentialModPackEntry> PACKS = new ConcurrentHashMap<>();

	private static final String PATH_PREFIX = ResourcePacks.MODID + "/mod-assets/";

	public interface PotentialModPackEntry {}

	public record ModPackEntry(UUID uuid, String path, String sha1, byte[] data) implements PotentialModPackEntry {

	}

	private static class EmptyEntry implements PotentialModPackEntry {
		private static final EmptyEntry EMPTY = new EmptyEntry();

		private EmptyEntry() {}
	}

	private static boolean putAssets(Path root, String subdir, Predicate<String> pathAcceptor, ZipOutputStream zip) throws IOException {
		var assets = root.resolve(subdir);
		MutableBoolean addedSomething = new MutableBoolean(false);
		if (Files.exists(assets)) {
			try (var paths = Files.walk(assets)) {
				paths.forEach(fileToCopy -> {
					var targetPath = assets.relativize(fileToCopy).toString().replace(
						"\\", "/"
					);
					if (Files.isRegularFile(fileToCopy) && pathAcceptor.test(subdir + "/" + targetPath)) {
						try {
							putZipEntry(
								zip, subdir + "/" + targetPath,
								Files.readAllBytes(fileToCopy)
							);
							addedSomething.setTrue();
						} catch (IOException e) {
							ResourcePacks.LOGGER.error(e.getMessage(), e);
						}
					}
				});
			}
		}
		return addedSomething.booleanValue();
	}

	private static byte[] mcmeta(String modName) {
		var pack = new JsonObject();
		pack.addProperty("description", modName);
		pack.addProperty("min_format", Math.max(69, SharedConstants.DATA_PACK_FORMAT_MAJOR - 50)); // Some leniency for ViaVersion, but I don't want to deal with the old format.
		pack.addProperty("max_format", SharedConstants.DATA_PACK_FORMAT_MAJOR + 50);
		var container = new JsonObject();
		container.add("pack", pack);
		return json(container);
	}

	@Nullable
	private static ModPackEntry getOrCreate(String modid, String name, Predicate<String> pathAcceptor) {
		var entry = PACKS.computeIfAbsent(modid, providedModId -> {
			var mod = FabricLoader.getInstance().getModContainer(providedModId);
			if (mod.isPresent()) {
				ByteArrayOutputStream bytes = new ByteArrayOutputStream();
				try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
					boolean addedAnyAsset = false;
					boolean addedIcon = false;
					for (var root : mod.get().getRootPaths()) {
						for (var subdir : List.of("assets")) {
							addedAnyAsset |= putAssets(root, subdir, pathAcceptor, zip);
						}
						var icon = mod.get().getMetadata().getIconPath(Integer.MAX_VALUE);
						if (icon.isPresent() && !addedIcon) {
							var file = root.resolve(icon.get());
							if (Files.exists(file) && Files.isRegularFile(file)) {
								putZipEntry(zip, "pack.png", Files.readAllBytes(file));
								addedIcon = true;
							}
						}
					}
					if (!addedAnyAsset) {
						return EmptyEntry.EMPTY;
					}
					putZipEntry(
						zip, "pack.mcmeta", mcmeta(name)
					);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}

				var byteArray = bytes.toByteArray();
				try {
					var hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(byteArray));
					return new ModPackEntry(
						UUID.nameUUIDFromBytes(
							(
								PATH_PREFIX + modid + "/" + hash
							).getBytes(StandardCharsets.UTF_8)
						),
						PATH_PREFIX + modid,
						hash,
						byteArray
					);
				} catch (NoSuchAlgorithmException e) {
					throw new RuntimeException(e);
				}
			}
			return null;
		});
		if (entry instanceof ModPackEntry e) return e;
		return null;
	}

	public static void addModAssets(String modid, String name, Predicate<String> pathAcceptor) {
		ServePackCallback.EVENT.register((path, verified) -> {
			if (verified && path.startsWith(PATH_PREFIX) && path.substring(PATH_PREFIX.length()).equals(modid)) {
				return Optional.ofNullable(getOrCreate(modid, name, pathAcceptor)).map(ModPackEntry::data);
			}
			return Optional.empty();
		});
		EarlyPackPacketsCallback.EVENT.register((server, profile, packetAdder) -> {
			var entry = getOrCreate(modid, name, pathAcceptor);
			if (entry != null) {
				packetAdder.accept(
					ResourcePackConfig.getConfig().createEnablePacket(entry.uuid, entry.path, entry.sha1)
				);
			}
		});
	}

	public static byte[] json(JsonElement json) {
		return GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
	}

	public static void putZipEntry(ZipOutputStream zip, String path, byte[] bytes) {
		try {
			ZipEntry entry = new ZipEntry(path);
			entry.setTime(0);   // no clock in the bytes: the same combinations hash the same
			zip.putNextEntry(entry);
			zip.write(bytes);
			zip.closeEntry();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

}
