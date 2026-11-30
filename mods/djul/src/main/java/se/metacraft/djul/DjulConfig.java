package se.metacraft.djul;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Configuration loaded from {@code config/djul.yml}: maps integer day numbers to a SHA-256 flag hash
 * and the list of item rewards granted on redemption.
 */
public record DjulConfig(Map<Integer, DayEntry> days) {

	public static final String DEFAULT_YAML = """
			# Djul configuration
			# Each key under 'days' is a day number, with a SHA-256 hex hash of the flag and a list of reward items.
			#
			# Example:
			# days:
			#   1:
			#     hash: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
			#     rewards:
			#       - item: "minecraft:diamond"
			#         count: 5
			#       - item: "minecraft:golden_apple"
			#   2:
			#     hash: "a665a45920422f9d417e4867efdc4fb8a04a1f3fff1fa07e998e86f7f7a27ae3"
			#     rewards:
			#       - item: "minecraft:netherite_sword"
			#         count: 1
			#         components:
			#           minecraft:custom_name: "Julsvärd"
			#           minecraft:enchantments:
			#             minecraft:sharpness: 5
			days: {}
			""";

	public DjulConfig {
		days = Collections.unmodifiableMap(new TreeMap<>(days));
	}

	public static DjulConfig empty() {
		return new DjulConfig(Map.of());
	}

	public Optional<DayEntry> getDay(int day) {
		return Optional.ofNullable(days.get(day));
	}

	/** Validates that every configured reward item and component patch resolves in the given registries. */
	public void validate(HolderLookup.Provider registries) throws ConfigException {
		List<String> errors = new ArrayList<>();
		for (var entry : days.entrySet()) {
			int day = entry.getKey();
			List<RewardEntry> rewards = entry.getValue().rewards();
			for (int i = 0; i < rewards.size(); i++) {
				try {
					rewards.get(i).validate(registries);
				} catch (ConfigException e) {
					errors.add("day " + day + " reward #" + (i + 1) + ": " + e.getMessage());
				}
			}
		}
		if (!errors.isEmpty()) {
			throw new ConfigException(String.join("; ", errors));
		}
	}

	/** Loads {@code path}, creating a commented default file first if it does not exist. */
	public static DjulConfig loadOrCreate(Path path) throws IOException, ConfigException {
		if (Files.notExists(path)) {
			Path parent = path.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
			Files.writeString(path, DEFAULT_YAML, StandardCharsets.UTF_8);
		}
		String content = Files.readString(path, StandardCharsets.UTF_8);
		return parseYaml(content);
	}

	/** Parses a YAML config string into a {@link DjulConfig}. */
	public static DjulConfig parseYaml(String content) throws ConfigException {
		Object raw;
		try {
			LoaderOptions options = new LoaderOptions();
			options.setAllowDuplicateKeys(false);
			Yaml yaml = new Yaml(new SafeConstructor(options));
			raw = yaml.load(content);
		} catch (YAMLException e) {
			throw new ConfigException("Invalid YAML syntax: " + e.getMessage(), e);
		}

		if (raw == null) {
			return empty();
		}
		if (!(raw instanceof Map<?, ?> root)) {
			throw new ConfigException("Root of djul.yml must be a YAML mapping");
		}

		Object daysObj = root.get("days");
		if (daysObj == null) {
			return empty();
		}
		if (!(daysObj instanceof Map<?, ?> daysMap)) {
			throw new ConfigException("'days' must be a mapping of day numbers to entries");
		}

		Map<Integer, DayEntry> parsedDays = new TreeMap<>();
		for (var entry : daysMap.entrySet()) {
			int day = parseDayKey(entry.getKey());
			if (parsedDays.containsKey(day)) {
				throw new ConfigException("Duplicate day entry: " + day);
			}
			parsedDays.put(day, parseDayEntry(day, entry.getValue()));
		}
		return new DjulConfig(parsedDays);
	}

	private static int parseDayKey(Object key) throws ConfigException {
		if (key instanceof Integer i) {
			return i;
		}
		if (key instanceof Number n) {
			double d = n.doubleValue();
			if (d == Math.rint(d) && d >= Integer.MIN_VALUE && d <= Integer.MAX_VALUE) {
				return n.intValue();
			}
		}
		if (key instanceof String s) {
			try {
				return Integer.parseInt(s.trim());
			} catch (NumberFormatException ignored) {
				// Fall through to error.
			}
		}
		throw new ConfigException("Day key must be an integer, got: " + key);
	}

	private static DayEntry parseDayEntry(int day, Object value) throws ConfigException {
		if (!(value instanceof Map<?, ?> map)) {
			throw new ConfigException("Day " + day + " must be a mapping with 'hash' and 'rewards'");
		}

		Object hashObj = map.get("hash");
		if (!(hashObj instanceof String hashStr)) {
			throw new ConfigException("Day " + day + " is missing a string 'hash'");
		}
		String normalizedHash;
		try {
			normalizedHash = FlagHasher.normalizeAndValidateHash(hashStr);
		} catch (IllegalArgumentException e) {
			throw new ConfigException("Day " + day + ": " + e.getMessage(), e);
		}

		Object rewardsObj = map.get("rewards");
		if (!(rewardsObj instanceof List<?> rewardsList)) {
			throw new ConfigException("Day " + day + " must define a 'rewards' list");
		}

		List<RewardEntry> rewards = new ArrayList<>(rewardsList.size());
		for (int i = 0; i < rewardsList.size(); i++) {
			rewards.add(parseReward(day, i + 1, rewardsList.get(i)));
		}
		return new DayEntry(normalizedHash, List.copyOf(rewards));
	}

	private static RewardEntry parseReward(int day, int index, Object value) throws ConfigException {
		String prefix = "Day " + day + " reward #" + index;
		if (!(value instanceof Map<?, ?> map)) {
			throw new ConfigException(prefix + " must be a mapping with 'item'");
		}

		Object itemObj = map.get("item");
		if (!(itemObj instanceof String itemStr) || itemStr.isBlank()) {
			throw new ConfigException(prefix + " is missing a string 'item'");
		}
		Identifier itemId = Identifier.tryParse(itemStr.trim());
		if (itemId == null) {
			throw new ConfigException(prefix + " has invalid item id: " + itemStr);
		}

		int count = 1;
		Object countObj = map.get("count");
		if (countObj != null) {
			if (countObj instanceof Integer i) {
				count = i;
			} else if (countObj instanceof Long l && l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
				count = (int) (long) l;
			} else {
				throw new ConfigException(prefix + " 'count' must be a 32-bit integer");
			}
			if (count < 1) {
				throw new ConfigException(prefix + " 'count' must be at least 1, got " + count);
			}
		}

		JsonElement componentsJson = null;
		Object componentsObj = map.get("components");
		if (componentsObj != null) {
			if (!(componentsObj instanceof Map<?, ?>)) {
				throw new ConfigException(prefix + " 'components' must be a mapping");
			}
			componentsJson = toJsonElement(componentsObj, prefix + " components");
		}

		return new RewardEntry(itemId, count, componentsJson);
	}

	private static JsonElement toJsonElement(Object value, String context) throws ConfigException {
		if (value == null) {
			return JsonNull.INSTANCE;
		}
		if (value instanceof Boolean b) {
			return new JsonPrimitive(b);
		}
		if (value instanceof Number n) {
			return new JsonPrimitive(n);
		}
		if (value instanceof String s) {
			return new JsonPrimitive(s);
		}
		if (value instanceof List<?> list) {
			JsonArray array = new JsonArray();
			for (Object item : list) {
				array.add(toJsonElement(item, context));
			}
			return array;
		}
		if (value instanceof Map<?, ?> map) {
			JsonObject obj = new JsonObject();
			for (var entry : map.entrySet()) {
				if (entry.getKey() == null) {
					throw new ConfigException(context + " contains a null key");
				}
				obj.add(String.valueOf(entry.getKey()), toJsonElement(entry.getValue(), context));
			}
			return obj;
		}
		throw new ConfigException(context + " contains unsupported value type: " + value.getClass().getSimpleName());
	}

	/** A single day's hash and item reward list. */
	public record DayEntry(String hash, List<RewardEntry> rewards) {
		/** Builds all concrete {@link ItemStack}s for this day's rewards. */
		public List<ItemStack> createStacks(HolderLookup.Provider registries) throws ConfigException {
			List<ItemStack> stacks = new ArrayList<>();
			for (RewardEntry reward : rewards) {
				stacks.addAll(reward.createStacks(registries));
			}
			return stacks;
		}
	}

	/** A single reward entry: item identifier, count, and optional Minecraft data components. */
	public record RewardEntry(Identifier itemId, int count, @Nullable JsonElement components) {

		public void validate(HolderLookup.Provider registries) throws ConfigException {
			if (!BuiltInRegistries.ITEM.containsKey(itemId)) {
				throw new ConfigException("unknown item '" + itemId + "'");
			}
			if (components != null) {
				parseComponents(registries);
			}
		}

		/** Resolves this reward into one or more stacks respecting the item's max stack size. */
		public List<ItemStack> createStacks(HolderLookup.Provider registries) throws ConfigException {
			if (!BuiltInRegistries.ITEM.containsKey(itemId)) {
				throw new ConfigException("unknown item '" + itemId + "'");
			}
			Item item = BuiltInRegistries.ITEM.getValue(itemId);
			ItemStack template = new ItemStack(item, 1);
			if (components != null) {
				template.applyComponents(parseComponents(registries));
			}

			int maxStack = Math.max(1, template.getMaxStackSize());
			int remaining = count;
			List<ItemStack> result = new ArrayList<>();
			while (remaining > 0) {
				int stackCount = Math.min(remaining, maxStack);
				result.add(template.copyWithCount(stackCount));
				remaining -= stackCount;
			}
			return result;
		}

		private DataComponentPatch parseComponents(HolderLookup.Provider registries) throws ConfigException {
			var ops = registries.createSerializationContext(JsonOps.INSTANCE);
			var parsed = DataComponentPatch.CODEC.parse(ops, components);
			return parsed.getOrThrow(err -> new ConfigException("invalid components for '" + itemId + "': " + err));
		}
	}

	/** Thrown when {@code config/djul.yml} cannot be parsed or validated. */
	public static class ConfigException extends Exception {
		public ConfigException(String message) {
			super(message);
		}

		public ConfigException(String message, Throwable cause) {
			super(message, cause);
		}
	}
}
