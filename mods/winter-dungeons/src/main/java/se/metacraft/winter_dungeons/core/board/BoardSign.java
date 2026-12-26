package se.metacraft.winter_dungeons.core.board;

import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.geometry.BlockLocation;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The floating text above a Dungeon's Difficulty Board and the book on its lectern (SPEC.md section 13): what it
 * says (in colour-scheme roles), where it floats and how the text display is tagged so it can be found again.
 */
public record BoardSign(String dimension, double x, double y, double z, List<List<Part>> lines) {
	/** On every board sign display. */
	public static final String MARK = "dungeons.board_sign";
	private static final String PREFIX = MARK + ".";
	/** Height of the text's bottom edge above the lectern block's base. */
	static final double HEIGHT = 1.2;
	private static final double TOLERANCE = 0.01;
	public static final String BOOK_AUTHOR = "Dungeons";
	public static final String BOOK_PAGE = "Right-click the lectern to choose a difficulty.";

	/** Which scheme colour a piece of text takes. */
	public enum Role { NAME, LABEL, VALUE }

	public record Part(Role role, String text) {
	}

	/** The Dungeon's sign, if it has a board. */
	public static Optional<BoardSign> of(Dungeon dungeon) {
		BlockLocation board = dungeon.board();
		if (board == null) {
			return Optional.empty();
		}
		return Optional.of(new BoardSign(board.dimension(), board.x() + 0.5, board.y() + HEIGHT, board.z() + 0.5,
				List.of(
						List.of(new Part(Role.NAME, dungeon.displayName())),
						List.of(new Part(Role.LABEL, "Choose Difficulty · "), new Part(Role.VALUE, "Right-click")))));
	}

	/** The entity tags a Dungeon's sign display carries. */
	public static Set<String> tags(String dungeonName) {
		return Set.of(MARK, PREFIX + dungeonName.toLowerCase(Locale.ROOT));
	}

	/** The (lower-case) Dungeon name a sign display belongs to, if it is one. */
	public static Optional<String> dungeonOf(Set<String> tags) {
		if (!tags.contains(MARK)) {
			return Optional.empty();
		}
		return tags.stream().filter(tag -> tag.startsWith(PREFIX)).map(tag -> tag.substring(PREFIX.length()))
				.findFirst();
	}

	/** Whether a display at this position is where this sign belongs (a stale one elsewhere is removed). */
	public boolean isAt(String dimension, double x, double y, double z) {
		return this.dimension.equals(dimension) && Math.abs(this.x - x) < TOLERANCE && Math.abs(this.y - y) < TOLERANCE
				&& Math.abs(this.z - z) < TOLERANCE;
	}

	public static String bookTitle(Dungeon dungeon) {
		return dungeon.displayName();
	}
}
