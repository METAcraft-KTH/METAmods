package se.metacraft.djul;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;

public class Djul implements ModInitializer {

	public static final String MODID = "djul";
	public static final String CONFIG_FILE_NAME = "djul.yml";
	public static final Logger LOGGER = LogManager.getLogger(MODID);

	private static volatile DjulConfig config = DjulConfig.empty();
	@Nullable
	private static volatile DjulClaims claims;

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MODID, path);
	}

	public static Path configPath() {
		return FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE_NAME);
	}

	public static DjulConfig getConfig() {
		return config;
	}

	@Nullable
	public static DjulClaims getClaims() {
		return claims;
	}

	@Override
	public void onInitialize() {
		DjulCommands.register();

		ServerLifecycleEvents.SERVER_STARTING.register(server -> {
			try {
				DjulConfig loaded = DjulConfig.loadOrCreate(configPath());
				loaded.validate(server.registryAccess());
				config = loaded;
				LOGGER.info("Loaded {} with {} day(s)", CONFIG_FILE_NAME, config.days().size());
			} catch (IOException | DjulConfig.ConfigException e) {
				config = DjulConfig.empty();
				LOGGER.error("Failed to load/validate {}: {}", configPath(), e.getMessage());
			}

			Path claimsPath = server.getWorldPath(LevelResource.ROOT).resolve(DjulClaims.FILE_NAME);
			try {
				claims = DjulClaims.load(claimsPath);
			} catch (IOException e) {
				// Leave claims null rather than replacing with an empty map that would overwrite the file.
				claims = null;
				LOGGER.error("Failed to load {}: {}", claimsPath, e.getMessage());
			}
		});

		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			claims = null;
			config = DjulConfig.empty();
		});
	}

	/**
	 * Reloads {@code config/djul.yml} (validating against {@code server}'s registries) and reloads
	 * {@code <world>/djul-claims.yml}. Leaves the previous config intact if loading or validation fails.
	 */
	public static DjulConfig reload(MinecraftServer server) throws IOException, DjulConfig.ConfigException {
		DjulConfig loaded = DjulConfig.loadOrCreate(configPath());
		loaded.validate(server.registryAccess());

		Path claimsPath = server.getWorldPath(LevelResource.ROOT).resolve(DjulClaims.FILE_NAME);
		DjulClaims currentClaims = claims;
		if (currentClaims != null && currentClaims.file().equals(claimsPath)) {
			currentClaims.reload();
		} else {
			claims = DjulClaims.load(claimsPath);
		}

		config = loaded;
		return loaded;
	}
}
