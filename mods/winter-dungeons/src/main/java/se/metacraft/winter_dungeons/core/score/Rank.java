package se.metacraft.winter_dungeons.core.score;

/** The grade a Run's score earns (user, 2026-12-12), from the lowest. */
public enum Rank {
	D("D", 0),
	C("C", 100),
	B("B", 160),
	A("A", 230),
	S("S", 269.5),
	S_PLUS("S+", 300);

	private final String letter;
	/** The least score for this rank. */
	private final double least;

	Rank(String letter, double least) {
		this.letter = letter;
		this.least = least;
	}

	public String letter() {
		return letter;
	}

	/** The rank of a score (already rounded to what is shown). */
	public static Rank of(double score) {
		Rank rank = D;
		for (Rank each : values()) {
			if (score >= each.least) {
				rank = each;
			}
		}
		return rank;
	}
}
