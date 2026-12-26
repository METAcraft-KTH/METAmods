package se.metacraft.winter_dungeons.mc.util;

import com.sun.net.httpserver.HttpServer;
import se.metacraft.winter_dungeons.core.config.ResourcePackSettings;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Gives vanilla clients the Boss' models and the jigsaws' pictures: zips the mod's own {@code assets}, serves the zip
 * over HTTP and offers it to joining players (SPEC.md section 15). Also written to {@code config/dungeons-resource-pack.zip} for
 * hosting it elsewhere. Only on dedicated servers; in singleplayer the mod's assets are already loaded.
 */
public final class ResourcePack {
	private static final UUID ID = UUID.nameUUIDFromBytes("dungeons:resource_pack".getBytes(StandardCharsets.UTF_8));
	private static final String META = """
			{"pack":{"description":"Dungeons","min_format":97,"max_format":200}}
			""";

	private static MinecraftServer.ServerResourcePackInfo offer;
	private static HttpServer http;
	private static ExecutorService workers;

	private ResourcePack() {
	}

	public static void start(MinecraftServer server) {
		ResourcePackSettings settings = DungeonsServer.get().config().resourcePack();
		if (!server.isDedicatedServer() || !settings.enabled()) {
			return;
		}
		try {
			byte[] zip = build();
			String sha1 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(zip));
			Files.write(FabricLoader.getInstance().getConfigDir().resolve("dungeons-resource-pack.zip"), zip);
			if (settings.selfHosted()) {
				serve(settings, zip, "/" + sha1 + ".zip");
			}
			String url = settings.downloadUrl(sha1);
			offer = new MinecraftServer.ServerResourcePackInfo(ID, url, sha1, settings.required(),
					Component.literal("Shows Krampus, his minions and the jigsaws."));
			DungeonsMod.LOGGER.info("Resource pack ({} KB, sha1 {}) offered at {}", zip.length / 1024, sha1, url);
		} catch (IOException | NoSuchAlgorithmException | LinkageError e) {
			// LinkageError: a Java without the jdk.httpserver module.
			DungeonsMod.LOGGER.error("The resource pack can't be offered; players will see neither Krampus nor the jigsaws"
					+ " as they should", e);
		}
	}

	private static void serve(ResourcePackSettings settings, byte[] zip, String path) throws IOException {
		InetSocketAddress at = settings.localOnly() ? new InetSocketAddress(InetAddress.getLoopbackAddress(), settings.port())
				: new InetSocketAddress(settings.port());
		http = HttpServer.create(at, 0);
		// "localhost" may be IPv4 or IPv6 to the client; the loopback address above is IPv4, which Java clients prefer.
		workers = Executors.newFixedThreadPool(2, task -> {
			Thread thread = new Thread(task, "Dungeons resource pack");
			thread.setDaemon(true);
			return thread;
		});
		http.setExecutor(workers);
		http.createContext("/", exchange -> {
			try (exchange) {
				if (!exchange.getRequestURI().getPath().equals(path)) {
					exchange.sendResponseHeaders(404, -1);
					return;
				}
				exchange.getResponseHeaders().set("Content-Type", "application/zip");
				exchange.sendResponseHeaders(200, zip.length);
				try (OutputStream body = exchange.getResponseBody()) {
					body.write(zip);
				}
			}
		});
		http.start();
	}

	/** The mod's {@code assets} folder as a resource pack; the same bytes every time for the same assets. */
	private static byte[] build() throws IOException {
		Path assets = FabricLoader.getInstance().getModContainer(DungeonsMod.MOD_ID)
				.flatMap(mod -> mod.findPath("assets")).orElseThrow(() -> new IOException("the mod has no assets"));
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(bytes); Stream<Path> files = Files.walk(assets)) {
			put(zip, "pack.mcmeta", META.getBytes(StandardCharsets.UTF_8));
			List<Path> sorted = files.filter(Files::isRegularFile).sorted().toList();
			for (Path file : sorted) {
				String name = "assets/" + assets.relativize(file).toString().replace('\\', '/');
				put(zip, name, Files.readAllBytes(file));
			}
		}
		return bytes.toByteArray();
	}

	private static void put(ZipOutputStream zip, String name, byte[] content) throws IOException {
		ZipEntry entry = new ZipEntry(name);
		entry.setTime(0);
		zip.putNextEntry(entry);
		zip.write(content);
		zip.closeEntry();
	}

	/** The pack to offer while players connect, unless {@code server.properties} already names one. */
	public static Optional<MinecraftServer.ServerResourcePackInfo> offer() {
		return Optional.ofNullable(offer);
	}

	/** If the server has a pack of its own, vanilla offered that one; ours comes on top. */
	public static void onJoin(ServerPlayer player) {
		MinecraftServer.ServerResourcePackInfo ours = offer;
		boolean offeredOther = player.level().getServer().getServerResourcePack()
				.filter(pack -> !pack.id().equals(ID)).isPresent();
		if (ours != null && offeredOther) {
			player.connection.send(new ClientboundResourcePackPushPacket(ours.id(), ours.url(), ours.hash(),
					ours.isRequired(), Optional.ofNullable(ours.prompt())));
		}
	}

	public static void stop() {
		offer = null;
		if (http != null) {
			http.stop(0);
			http = null;
			workers.shutdownNow();
		}
	}
}
