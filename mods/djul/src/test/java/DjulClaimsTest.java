import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.metacraft.djul.DjulClaims;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DjulClaimsTest {

	private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000a11c");
	private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-000000000b0b");

	@Test
	public void persistsClaimsAcrossReloads(@TempDir Path worldDir) throws Exception {
		Path file = worldDir.resolve(DjulClaims.FILE_NAME);
		DjulClaims claims = DjulClaims.load(file);

		assertFalse(Files.exists(file), "claims file should not be created until a claim happens");
		assertFalse(claims.hasClaimed(ALICE, 1));

		claims.markClaimed(ALICE, 2);
		claims.markClaimed(ALICE, 1);
		claims.markClaimed(BOB, 1);

		assertTrue(Files.exists(file));
		assertTrue(claims.hasClaimed(ALICE, 1));
		assertTrue(claims.hasClaimed(ALICE, 2));
		assertFalse(claims.hasClaimed(ALICE, 3));
		assertTrue(claims.hasClaimed(BOB, 1));
		assertFalse(claims.hasClaimed(BOB, 2));

		DjulClaims reloaded = DjulClaims.load(file);
		assertEquals(Set.of(1, 2), reloaded.getClaimedDays(ALICE));
		assertEquals(Set.of(1), reloaded.getClaimedDays(BOB));
	}

	@Test
	public void reloadReflectsManualFileRemoval(@TempDir Path worldDir) throws Exception {
		Path file = worldDir.resolve(DjulClaims.FILE_NAME);
		DjulClaims claims = DjulClaims.load(file);
		claims.markClaimed(ALICE, 1);
		assertTrue(claims.hasClaimed(ALICE, 1));

		Files.delete(file);
		claims.reload();
		assertFalse(claims.hasClaimed(ALICE, 1));
	}

	@Test
	public void rejectsCorruptedClaimsFileWithoutOverwriting(@TempDir Path worldDir) throws Exception {
		Path file = worldDir.resolve(DjulClaims.FILE_NAME);
		String broken = "claims:\n  not-a-uuid:\n    - 1\n";
		Files.writeString(file, broken, StandardCharsets.UTF_8);

		assertThrows(IOException.class, () -> DjulClaims.load(file));
		assertEquals(broken, Files.readString(file, StandardCharsets.UTF_8));
	}
}
