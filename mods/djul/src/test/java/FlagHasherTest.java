import org.junit.jupiter.api.Test;
import se.metacraft.djul.FlagHasher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class FlagHasherTest {

	private static final String EMPTY_SHA256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";
	private static final String HELLO_SHA256 = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824";

	@Test
	public void computesStandardSha256Hex() {
		assertEquals(EMPTY_SHA256, FlagHasher.sha256Hex(""));
		assertEquals(HELLO_SHA256, FlagHasher.sha256Hex("hello"));
	}

	@Test
	public void matchesCorrectFlagCaseInsensitiveOnHexHash() {
		assertTrue(FlagHasher.matches("hello", HELLO_SHA256));
		assertTrue(FlagHasher.matches("hello", HELLO_SHA256.toUpperCase()));
		assertFalse(FlagHasher.matches("Hello", HELLO_SHA256));
		assertFalse(FlagHasher.matches("wrong", HELLO_SHA256));
	}

	@Test
	public void handlesUtf8Flags() {
		String flag = "djul{god_jul_åäö}";
		String hash = FlagHasher.sha256Hex(flag);
		assertTrue(FlagHasher.matches(flag, hash));
		assertFalse(FlagHasher.matches("djul{god_jul_aao}", hash));
	}

	@Test
	public void rejectsInvalidHashes() {
		assertThrows(IllegalArgumentException.class, () -> FlagHasher.normalizeAndValidateHash(null));
		assertThrows(IllegalArgumentException.class, () -> FlagHasher.normalizeAndValidateHash("short"));
		assertThrows(IllegalArgumentException.class, () -> FlagHasher.normalizeAndValidateHash("z".repeat(64)));
	}
}
