package se.metacraft.djul;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/** SHA-256 hashing and constant-time comparison for djul flags. */
public final class FlagHasher {

	private static final HexFormat HEX = HexFormat.of();
	private static final int SHA256_HEX_LENGTH = 64;

	private FlagHasher() {}

	/** Computes the lowercase hex SHA-256 digest of {@code input} (UTF-8). */
	public static String sha256Hex(String input) {
		return HEX.formatHex(sha256Bytes(input));
	}

	/** Validates a 64-character hex SHA-256 hash and normalizes it to lowercase. */
	public static String normalizeAndValidateHash(String rawHash) {
		if (rawHash == null) {
			throw new IllegalArgumentException("hash is missing");
		}
		String normalized = rawHash.trim().toLowerCase(Locale.ROOT);
		if (normalized.length() != SHA256_HEX_LENGTH) {
			throw new IllegalArgumentException(
					"hash must be a 64-character SHA-256 hex string (got length " + normalized.length() + ")"
			);
		}
		for (int i = 0; i < normalized.length(); i++) {
			char c = normalized.charAt(i);
			boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
			if (!hex) {
				throw new IllegalArgumentException("hash contains non-hex character '" + c + "'");
			}
		}
		return normalized;
	}

	/** Returns {@code true} if the SHA-256 digest of {@code flag} matches {@code expectedHexHash}. */
	public static boolean matches(String flag, String expectedHexHash) {
		byte[] actual = sha256Bytes(flag);
		byte[] expected = HEX.parseHex(normalizeAndValidateHash(expectedHexHash));
		return MessageDigest.isEqual(actual, expected);
	}

	private static byte[] sha256Bytes(String input) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return digest.digest(input.getBytes(StandardCharsets.UTF_8));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is not available", e);
		}
	}
}
