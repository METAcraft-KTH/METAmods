package se.metacraft.winter_dungeons.mc.config;

import com.mojang.serialization.DataResult;
import se.metacraft.config.container.ConfigContainer;
import se.metacraft.config.container.ReloadCause;
import se.metacraft.config.util.helper.JanksonHelper;
import se.metacraft.lib.util.helper.JsonHelper;
import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.dungeon.DungeonException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * {@code config/dungeons.json} ({@link ConfigCodecs}) in a {@link ConfigContainer}, so it can be edited in METAcraft's
 * config screen too. Unlike with the container by itself, a file that can't be used is left as it is, and
 * {@link #load} says what is wrong with it.
 */
public final class ConfigFile {
	private static final String SCREEN = "winter-dungeons";

	private final Path path;
	private final ConfigCodecs codecs;
	private final ConfigContainer<DungeonsConfig> container;
	/** Why the file wasn't used when it was last read, or {@code null}. */
	private DungeonException refusal;

	/** @param knownSound whether a sound id exists (the game's sound registry) */
	public ConfigFile(Path path, Predicate<String> knownSound) {
		this.path = path;
		this.codecs = new ConfigCodecs(knownSound);
		this.container = ConfigContainer.Builder.create(codecs.config(), DungeonsConfig::defaults).withPath(path)
				.setReloader(this::reload).build(SCREEN);
	}

	/** The settings in use. Only after the first {@link #load}: the container would overwrite a broken file. */
	public DungeonsConfig get() {
		return container.get();
	}

	/**
	 * Reads the file, writing it with the defaults first if it doesn't exist. Keys missing from it fall back to the
	 * defaults.
	 *
	 * @throws DungeonException if the file is invalid or can't be written (the message says why); the settings stay as they were, or are the
	 *                          defaults if there were none
	 */
	public DungeonsConfig load() throws DungeonException {
		Optional<String> unwritten = Files.exists(path) ? Optional.empty() : writeDefaults();
		container.reload();
		if (unwritten.isPresent()) {
			throw new DungeonException(path.getFileName() + " can't be written: " + unwritten.get());
		}
		if (refusal != null) {
			throw refusal;
		}
		return container.get();
	}

	/** Returns why it couldn't. */
	private Optional<String> writeDefaults() {
		try {
			Files.createDirectories(path.toAbsolutePath().getParent());
			JanksonHelper.saveUnsafely(path, container.codec(), DungeonsConfig.defaults(), ops -> ops);
			return Optional.empty();
		} catch (IOException e) {
			return Optional.of(e.toString());
		}
	}

	/** Never {@code null}: without settings the container would back the file up and replace it. */
	private DungeonsConfig reload(DungeonsConfig old, Supplier<Optional<DungeonsConfig>> ignored, ReloadCause cause) {
		// Not JanksonHelper: its parser is shared, and after a syntax error it fails on the next file, too.
		DataResult<DungeonsConfig> read = JsonHelper.load(path, codecs.file());
		refusal = read.error().map(error -> new DungeonException(path.getFileName() + " is invalid: " + error.message()))
				.orElse(null);
		return read.result().orElse(old != null ? old : DungeonsConfig.defaults());
	}
}
