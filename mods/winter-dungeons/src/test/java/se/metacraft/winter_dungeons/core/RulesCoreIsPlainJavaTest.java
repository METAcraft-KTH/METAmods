package se.metacraft.winter_dungeons.core;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** SPEC.md section 11: the rules core has no Minecraft (or Fabric) types, so it stays unit-testable. */
class RulesCoreIsPlainJavaTest {
	@Test
	void rulesCoreSourcesDoNotReferenceMinecraftOrFabric() throws Exception {
		Path core = Path.of("src/main/java/se/metacraft/winter_dungeons/core");
		try (Stream<Path> files = Files.walk(core)) {
			List<String> offenders = files.filter(f -> f.toString().endsWith(".java"))
					.filter(f -> {
						try {
							String source = Files.readString(f);
							return source.contains("net.minecraft") || source.contains("net.fabricmc")
									|| source.contains("com.mojang");
						} catch (Exception e) {
							throw new RuntimeException(e);
						}
					})
					.map(f -> f.getFileName().toString())
					.toList();
			assertEquals(List.of(), offenders);
		}
	}
}
