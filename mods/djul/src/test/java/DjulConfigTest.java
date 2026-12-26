import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.metacraft.djul.DjulConfig;
import se.metacraft.djul.FlagHasher;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DjulConfigTest {

	private static RegistryAccess.Frozen registries;

	@BeforeAll
	static void boot() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
	}

	@Test
	public void loadOrCreateWritesDefaultAndParsesEmpty(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("djul.yml");
		DjulConfig config = DjulConfig.loadOrCreate(file);
		assertTrue(Files.exists(file));
		assertTrue(config.days().isEmpty());
	}

	@Test
	public void parsesDaysHashesCountsAndComponents() throws Exception {
		String hash1 = FlagHasher.sha256Hex("flag-one");
		String hash2 = FlagHasher.sha256Hex("flag-two").toUpperCase();

		String yaml = String.join("\n",
				"days:",
				"  1:",
				"    hash: \"" + hash1 + "\"",
				"    rewards:",
				"      - item: \"minecraft:diamond\"",
				"        count: 100",
				"      - item: \"minecraft:golden_apple\"",
				"  \"2\":",
				"    hash: \"" + hash2 + "\"",
				"    rewards:",
				"      - item: \"minecraft:diamond_sword\"",
				"        count: 2",
				"        components:",
				"          minecraft:custom_name: \"Julsvärd\""
		);

		DjulConfig config = DjulConfig.parseYaml(yaml);
		config.validate(registries);

		assertEquals(2, config.days().size());

		DjulConfig.DayEntry day1 = config.getDay(1).orElseThrow();
		assertEquals(hash1, day1.hash());
		assertEquals(2, day1.rewards().size());
		assertEquals(Identifier.parse("minecraft:diamond"), day1.rewards().get(0).itemId());
		assertEquals(100, day1.rewards().get(0).count());
		assertNull(day1.rewards().get(0).components());
		assertEquals(Identifier.parse("minecraft:golden_apple"), day1.rewards().get(1).itemId());
		assertEquals(1, day1.rewards().get(1).count());

		DjulConfig.DayEntry day2 = config.getDay(2).orElseThrow();
		assertEquals(hash2.toLowerCase(), day2.hash());
		assertEquals(1, day2.rewards().size());
		assertEquals(Identifier.parse("minecraft:diamond_sword"), day2.rewards().get(0).itemId());
		assertEquals(2, day2.rewards().get(0).count());
		assertNotNull(day2.rewards().get(0).components());
	}

	@Test
	public void rejectsInvalidConfigEntries() throws Exception {
		String validHash = FlagHasher.sha256Hex("ok");

		assertThrows(DjulConfig.ConfigException.class, () -> DjulConfig.parseYaml("days:\n  abc:\n    hash: \"" + validHash + "\"\n    rewards: []"));
		assertThrows(DjulConfig.ConfigException.class, () -> DjulConfig.parseYaml("days:\n  1:\n    hash: \"not-a-hash\"\n    rewards: []"));
		assertThrows(DjulConfig.ConfigException.class, () -> DjulConfig.parseYaml("days:\n  1:\n    hash: \"" + validHash + "\""));
		assertThrows(DjulConfig.ConfigException.class, () -> DjulConfig.parseYaml("days:\n  1:\n    hash: \"" + validHash + "\"\n    rewards:\n      - item: \"minecraft:diamond\"\n        count: 0"));
		assertThrows(DjulConfig.ConfigException.class, () -> DjulConfig.parseYaml("days:\n  1:\n    hash: \"" + validHash + "\"\n    rewards:\n      - item: \"minecraft:diamond\"\n        count: 9999999999"));
		assertThrows(DjulConfig.ConfigException.class, () -> DjulConfig.parseYaml(String.join("\n",
				"days:",
				"  1:",
				"    hash: \"" + validHash + "\"",
				"    rewards: []",
				"  1:",
				"    hash: \"" + validHash + "\"",
				"    rewards: []"
		)));
		assertThrows(DjulConfig.ConfigException.class, () -> DjulConfig.parseYaml("days:\n  1:\n    hash: \"" + validHash + "\"\n    rewards:\n      - item: \"INVALID ID!!\""));

		DjulConfig unknownItem = DjulConfig.parseYaml(String.join("\n",
				"days:",
				"  1:",
				"    hash: \"" + validHash + "\"",
				"    rewards:",
				"      - item: \"nope:does_not_exist\""
		));
		assertThrows(DjulConfig.ConfigException.class, () -> unknownItem.validate(registries));

		DjulConfig invalidComponent = DjulConfig.parseYaml(String.join("\n",
				"days:",
				"  1:",
				"    hash: \"" + validHash + "\"",
				"    rewards:",
				"      - item: \"minecraft:diamond\"",
				"        components:",
				"          nope:fake_component: 123"
		));
		assertThrows(DjulConfig.ConfigException.class, () -> invalidComponent.validate(registries));
	}
}
