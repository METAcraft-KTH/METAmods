package se.metacraft.djul;

import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.representer.Representer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Tracks which days each player has claimed, persisted as a standalone YAML file inside the world folder
 * ({@code <world>/djul-claims.yml}) so it can be cleanly removed when the event ends.
 */
public final class DjulClaims {

	public static final String FILE_NAME = "djul-claims.yml";

	private final Path file;
	private final Map<UUID, Set<Integer>> claims = new HashMap<>();

	public DjulClaims(Path file) {
		this.file = file;
	}

	/** Loads existing claims from {@code file}, or returns an empty tracker if the file does not exist yet. */
	public static DjulClaims load(Path file) throws IOException {
		DjulClaims instance = new DjulClaims(file);
		instance.reload();
		return instance;
	}

	public Path file() {
		return file;
	}

	public synchronized boolean hasClaimed(UUID playerId, int day) {
		Set<Integer> days = claims.get(playerId);
		return days != null && days.contains(day);
	}

	public synchronized Set<Integer> getClaimedDays(UUID playerId) {
		Set<Integer> days = claims.get(playerId);
		if (days == null) {
			return Set.of();
		}
		return Collections.unmodifiableSet(new TreeSet<>(days));
	}

	/**
	 * Marks {@code day} as claimed by {@code playerId} and immediately writes the claims file to disk.
	 * If writing fails, the in-memory change is rolled back before rethrowing.
	 */
	public synchronized void markClaimed(UUID playerId, int day) throws IOException {
		Set<Integer> days = claims.computeIfAbsent(playerId, id -> new TreeSet<>());
		if (!days.add(day)) {
			return;
		}
		try {
			save();
		} catch (IOException e) {
			days.remove(day);
			if (days.isEmpty()) {
				claims.remove(playerId);
			}
			throw e;
		}
	}

	/** Reloads claims from disk if the file exists; clears claims if the file was deleted. */
	public synchronized void reload() throws IOException {
		if (Files.notExists(file)) {
			claims.clear();
			return;
		}
		String content = Files.readString(file, StandardCharsets.UTF_8);
		Map<UUID, Set<Integer>> loaded = parse(content);
		claims.clear();
		claims.putAll(loaded);
	}

	/** Saves the current claims map atomically to {@code file}. */
	public synchronized void save() throws IOException {
		Path parent = file.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}

		String serialized = serialize(claims);
		Path temp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(temp, serialized, StandardCharsets.UTF_8);
		try {
			Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private static Map<UUID, Set<Integer>> parse(String content) throws IOException {
		Object raw;
		try {
			LoaderOptions options = new LoaderOptions();
			options.setAllowDuplicateKeys(false);
			Yaml yaml = new Yaml(new SafeConstructor(options));
			raw = yaml.load(content);
		} catch (YAMLException e) {
			throw new IOException("Invalid YAML in " + FILE_NAME + ": " + e.getMessage(), e);
		}

		if (raw == null) {
			return Map.of();
		}
		if (!(raw instanceof Map<?, ?> root)) {
			throw new IOException("Root of " + FILE_NAME + " must be a YAML mapping");
		}
		Object claimsObj = root.get("claims");
		if (claimsObj == null) {
			return Map.of();
		}
		if (!(claimsObj instanceof Map<?, ?> claimsMap)) {
			throw new IOException("'claims' in " + FILE_NAME + " must be a mapping");
		}

		Map<UUID, Set<Integer>> parsed = new HashMap<>();
		for (var entry : claimsMap.entrySet()) {
			UUID uuid;
			try {
				uuid = UUID.fromString(String.valueOf(entry.getKey()).trim());
			} catch (IllegalArgumentException e) {
				throw new IOException("Invalid UUID in " + FILE_NAME + ": " + entry.getKey(), e);
			}

			if (entry.getValue() == null) {
				continue;
			}
			if (!(entry.getValue() instanceof List<?> dayList)) {
				throw new IOException("Claimed days for " + uuid + " must be a list");
			}
			Set<Integer> days = new TreeSet<>();
			for (Object dayObj : dayList) {
				if (dayObj instanceof Integer i) {
					days.add(i);
				} else if (dayObj instanceof Long l && l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
					days.add((int) (long) l);
				} else if (dayObj instanceof String s) {
					try {
						days.add(Integer.parseInt(s.trim()));
					} catch (NumberFormatException e) {
						throw new IOException("Invalid day number for " + uuid + ": " + dayObj, e);
					}
				} else {
					throw new IOException("Invalid day number for " + uuid + ": " + dayObj);
				}
			}
			if (!days.isEmpty()) {
				parsed.put(uuid, days);
			}
		}
		return parsed;
	}

	private static String serialize(Map<UUID, Set<Integer>> claims) {
		Map<String, List<Integer>> sorted = new TreeMap<>();
		for (var entry : claims.entrySet()) {
			if (!entry.getValue().isEmpty()) {
				sorted.put(entry.getKey().toString(), new ArrayList<>(new TreeSet<>(entry.getValue())));
			}
		}
		Map<String, Object> root = new LinkedHashMap<>();
		root.put("claims", sorted);

		DumperOptions options = new DumperOptions();
		options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
		options.setIndent(2);
		options.setPrettyFlow(true);
		Yaml yaml = new Yaml(new Representer(options), options);
		return yaml.dump(root);
	}
}
