package se.metacraft.winter_dungeons.core.score;

import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.run.EndCause;
import se.metacraft.winter_dungeons.core.util.Clock;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;

/**
 * How well a party played a Run, shown when it ends (user, 2026-12-12). Four categories make up to 300:
 * <ul>
 * <li>Time, 0-75: 75 with half the time limit or more left, less in proportion below; only a Victory has time left.</li>
 * <li>Mobs, 0-50: the share of the Run's mobs that were killed.</li>
 * <li>Deaths, 0-100: 0.8 to the power of deaths per player, so one death each leaves 80 for any party size (user,
 * 2026-12-26). Solo: 100, 80, 64...</li>
 * <li>Puzzles, 0-75: the average of the rails and the jigsaws (each 0-75), or the one the Dungeon has. Rails: 75, -3
 * for every rail mined, 0 if the Room wasn't done. Jigsaws: the average of the puzzles; each loses the share its
 * moves went over the fewest that solve it plus 15% (rounded up), and an unsolved one is 0.</li>
 * </ul>
 * That sum is multiplied by the Difficulty's {@link Difficulty#scoreMultiplier}, then every present turned in adds 3 and
 * every time the cart was sent back to its start takes 5 (never below 0). The total, rounded to one decimal, gives the {@link Rank}. Every line carries what to show when it is hovered: how
 * its points came about and what each player did.
 *
 * @param subtotalDetails hover text of the subtotal line
 * @param presentDetails  hover text of the presents line
 * @param cartResets      times the cart was sent back to its start
 * @param cartPoints      what they cost (0 or less)
 * @param cartDetails     hover text of the cart line
 */
public record RunScore(List<Line> lines, double subtotal, Difficulty difficulty, double multiplied, int presents,
		double presentPoints, int cartResets, double cartPoints, double total, Rank rank, List<String> subtotalDetails,
		List<String> presentDetails, List<String> cartDetails) {

	public static final double TIME_MAX = 75;
	public static final double MOBS_MAX = 50;
	public static final double DEATHS_MAX = 100;
	public static final double PUZZLES_MAX = 75;
	/** With this share of the time limit left the time is worth its most. */
	public static final double FULL_TIME_SHARE = 0.5;
	/** What is left after one death per player. */
	public static final double DEATH_KEEPS = 0.8;
	public static final double RAIL_MINED = 3;
	/** The jigsaw moves allowed over the fewest, rounded up. */
	public static final int LEEWAY_PERCENT = 15;
	public static final double PRESENT_POINTS = 3;
	/** Off the total each time the cart is sent back to its start (user, 2026-12-12). */
	public static final double CART_RESET_POINTS = 5;

	public RunScore {
		lines = List.copyOf(lines);
		subtotalDetails = List.copyOf(subtotalDetails);
		presentDetails = List.copyOf(presentDetails);
		cartDetails = List.copyOf(cartDetails);
	}

	/**
	 * One category, or a part of one.
	 *
	 * @param detail  a short summary, e.g. {@code 18/20 killed}
	 * @param indent  0 for a category, 1 for a part of one
	 * @param details the hover text, one line each
	 */
	public record Line(String label, String detail, double points, double max, int indent, List<String> details) {
		public Line {
			details = List.copyOf(details);
		}

		/** 0 to 1. */
		public double share() {
			return max <= 0 ? 1 : Math.max(0, Math.min(1, points / max));
		}
	}

	/** The rails Room of a Run. */
	public record Rails(boolean done, int mined) {
	}

	/**
	 * One jigsaw of a Run.
	 *
	 * @param fewest the fewest swaps that solve it from how it lay at the start
	 * @param taken  the swaps made on it
	 */
	public record Puzzle(int fewest, int taken, boolean solved) {
		/** The fewest plus 15%, rounded up. */
		public int allowed() {
			return (fewest * (100 + LEEWAY_PERCENT) + 99) / 100;
		}

		/** 1 within the allowed moves; less by the share of extra moves; 0 if unsolved or at twice the allowed. */
		public double share() {
			if (!solved) {
				return 0;
			}
			int allowed = allowed();
			int extra = taken - allowed;
			if (extra <= 0) {
				return 1;
			}
			return allowed == 0 ? 0 : Math.max(0, 1 - (double) extra / allowed);
		}

		/** Out of {@link #PUZZLES_MAX}; the Run's jigsaws are worth the average of these. */
		public double points() {
			return PUZZLES_MAX * share();
		}
	}

	/** What one Participant did in the Run. */
	public record Player(String name, int kills, int deaths, int railsMined, int swaps, int presentsFound, int cartResets) {
	}

	/**
	 * Everything the score is worked out from.
	 *
	 * @param presents        turned in at the tree
	 * @param presentsOffered there were to find
	 * @param presentsCarried found but not turned in
	 * @param rails           empty if the Dungeon has no rails
	 * @param jigsaws         empty if the Dungeon has no jigsaws; an empty list if they never appeared
	 * @param cartResets      times the cart was sent back to its start
	 */
	public record Play(Difficulty difficulty, EndCause cause, long elapsedTicks, long timeLimitTicks, int mobsKilled,
			int mobsExpected, int deaths, int presents, int presentsOffered, int presentsCarried, Optional<Rails> rails,
			Optional<List<Puzzle>> jigsaws, int cartResets, List<Player> players) {
		public Play {
			players = List.copyOf(players);
		}
	}

	public static RunScore of(Play play) {
		List<Line> lines = new ArrayList<>();
		double time = time(play, lines);
		double mobs = mobs(play, lines);
		double deaths = deaths(play, lines);
		double puzzles = puzzles(play, lines);
		double subtotal = time + mobs + deaths + puzzles;
		double factor = play.difficulty().scoreMultiplier();
		double multiplied = subtotal * factor;
		double presentPoints = play.presents() * PRESENT_POINTS;
		double cartPoints = -play.cartResets() * CART_RESET_POINTS;
		double total = round(Math.max(0, multiplied + presentPoints + cartPoints));
		List<String> subtotalDetails = List.of(
				"Time " + format(time) + " + Mobs " + format(mobs) + " + Deaths " + format(deaths) + " + Puzzles "
						+ format(puzzles) + " = " + format(subtotal),
				play.difficulty().displayName() + ": × " + format(factor) + " (Easy × 0.8, Normal × 1, Hard × 1.2)");
		List<String> presentDetails = new ArrayList<>();
		presentDetails.add(play.presents() + " of " + play.presentsOffered() + " turned in at the tree, "
				+ format(PRESENT_POINTS) + " points each");
		if (play.presentsCarried() > 0) {
			presentDetails.add(play.presentsCarried() + " found but never turned in (no points)");
		}
		presentDetails.addAll(perPlayer(play, "Found", Player::presentsFound, false));
		List<String> cartDetails = new ArrayList<>();
		cartDetails.add("The cart was sent back to its start " + play.cartResets()
				+ (play.cartResets() == 1 ? " time" : " times") + ", " + format(CART_RESET_POINTS) + " points off each");
		cartDetails.addAll(perPlayer(play, "Sent back", Player::cartResets, true));
		return new RunScore(lines, subtotal, play.difficulty(), multiplied, play.presents(), presentPoints,
				play.cartResets(), cartPoints, total, Rank.of(total), subtotalDetails, presentDetails, cartDetails);
	}

	private static double time(Play play, List<Line> lines) {
		long limit = play.timeLimitTicks();
		if (play.cause() != EndCause.VICTORY || limit <= 0) {
			String end = switch (play.cause()) {
				case TIME_UP -> "Time ran out";
				case DEFEATED -> "The whole party fell";
				default -> "Not cleared";
			};
			lines.add(new Line("Time", "not cleared", 0, TIME_MAX, 0, List.of(end + " after " + Clock.format(Math.min(
					play.elapsedTicks(), Math.max(limit, 0)) ) + ".", "Only a Victory scores time.")));
			return 0;
		}
		long left = Math.max(0, limit - play.elapsedTicks());
		double share = (double) left / limit;
		double points = Math.min(TIME_MAX, TIME_MAX * share / FULL_TIME_SHARE);
		lines.add(new Line("Time", Clock.format(left) + " left", points, TIME_MAX, 0, List.of(
				"Cleared in " + Clock.format(play.elapsedTicks()) + " of " + Clock.format(limit),
				Clock.format(left) + " left (" + Math.round(share * 100) + "%)",
				"Full " + format(TIME_MAX) + " points with " + Math.round(FULL_TIME_SHARE * 100) + "% or more left")));
		return points;
	}

	private static double mobs(Play play, List<Line> lines) {
		int expected = play.mobsExpected();
		int killed = Math.min(play.mobsKilled(), expected);
		double points = expected == 0 ? MOBS_MAX : MOBS_MAX * killed / expected;
		List<String> details = new ArrayList<>();
		if (expected == 0) {
			details.add("This Run had no mobs to kill");
		} else {
			details.add(killed + " of " + expected + " mobs killed (" + Math.round(100.0 * killed / expected) + "%)");
			details.add("Mobs nobody came near count too; the Boss and his summons don't");
		}
		List<String> players = new ArrayList<>(perPlayer(play, "Kills", Player::kills, false));
		int byPlayers = play.players().stream().mapToInt(Player::kills).sum();
		if (!players.isEmpty() && killed > byPlayers) {
			players.add("  Other causes: " + (killed - byPlayers));
		}
		details.addAll(players);
		lines.add(new Line("Mobs", expected == 0 ? "none" : killed + "/" + expected + " killed", points, MOBS_MAX, 0,
				details));
		return points;
	}

	private static double deaths(Play play, List<Line> lines) {
		int deaths = Math.max(0, play.deaths());
		int party = Math.max(1, play.players().size());
		double keeps = Math.pow(DEATH_KEEPS, 1.0 / party);
		double points = DEATHS_MAX * Math.pow(keeps, deaths);
		List<String> details = new ArrayList<>();
		if (deaths == 0) {
			details.add("Nobody fell");
		} else {
			StringBuilder steps = new StringBuilder(format(DEATHS_MAX));
			double left = DEATHS_MAX;
			for (int i = 0; i < Math.min(deaths, 6); i++) {
				left *= keeps;
				steps.append(" → ").append(format(left));
			}
			details.add(deaths + (deaths == 1 ? " death" : " deaths") + ", each takes " + format(100 * (1 - keeps))
					+ "% of what is left" + (party == 1 ? "" : " (party of " + party + ")"));
			details.add(steps + (deaths > 6 ? " → ..." : ""));
		}
		details.addAll(perPlayer(play, "Deaths", Player::deaths, true));
		lines.add(new Line("Deaths", deaths == 0 ? "none" : String.valueOf(deaths), points, DEATHS_MAX, 0, details));
		return points;
	}

	private static double puzzles(Play play, List<Line> lines) {
		List<Line> parts = new ArrayList<>();
		List<Double> scores = new ArrayList<>();
		play.rails().ifPresent(rails -> {
			double points = rails.done() ? Math.max(0, PUZZLES_MAX - RAIL_MINED * rails.mined()) : 0;
			List<String> details = new ArrayList<>();
			if (rails.done()) {
				details.add(rails.mined() + (rails.mined() == 1 ? " rail" : " rails") + " mined, "
						+ format(RAIL_MINED) + " points off each");
			} else {
				details.add("The rails were never finished: 0 points");
			}
			details.addAll(perPlayer(play, "Mined", Player::railsMined, true));
			parts.add(new Line("Rails", rails.done() ? rails.mined() + " mined" : "not done", points, PUZZLES_MAX, 1,
					details));
			scores.add(points);
		});
		play.jigsaws().ifPresent(jigsaws -> {
			double points = jigsaws.isEmpty() ? 0
					: PUZZLES_MAX * jigsaws.stream().mapToDouble(Puzzle::share).average().orElse(0);
			List<String> details = new ArrayList<>(jigsawDetails(jigsaws));
			details.addAll(perPlayer(play, "Swaps", Player::swaps, false));
			parts.add(new Line("Jigsaws", jigsaws.isEmpty() ? "not reached"
					: jigsaws.stream().filter(Puzzle::solved).count() + "/" + jigsaws.size() + " solved", points,
					PUZZLES_MAX, 1, details));
			scores.add(points);
		});
		double points = scores.isEmpty() ? PUZZLES_MAX : scores.stream().mapToDouble(d -> d).average().orElse(0);
		List<String> details = scores.isEmpty() ? List.of("This Dungeon has no puzzles: full points")
				: scores.size() == 2 ? List.of("Average of Rails and Jigsaws")
				: List.of("Only " + parts.getFirst().label() + " in this Dungeon");
		String detail = scores.size() == 2 ? "average of the two below" : scores.size() == 1 ? "from the one below" : "";
		lines.add(new Line("Puzzles", detail, points, PUZZLES_MAX, 0, details));
		lines.addAll(parts);
		return points;
	}

	private static List<String> jigsawDetails(List<Puzzle> jigsaws) {
		if (jigsaws.isEmpty()) {
			return List.of("The puzzles were never reached: 0 points");
		}
		List<String> details = new ArrayList<>();
		details.add("Allowed moves: the fewest possible + " + LEEWAY_PERCENT + "%, rounded up");
		details.add("Every move over that costs its share of the puzzle");
		for (int i = 0; i < jigsaws.size(); i++) {
			Puzzle puzzle = jigsaws.get(i);
			details.add("  Puzzle " + (i + 1) + ": " + (puzzle.solved()
					? puzzle.taken() + " moves / " + puzzle.allowed() + " allowed → " + Math.round(puzzle.share() * 100) + "%"
					: "unsolved → 0%"));
		}
		return details;
	}

	/**
	 * {@code Kills:} and a line per player, most first; empty for a lone player who did nothing worth listing.
	 *
	 * @param fewestFirst for things that are better low, like deaths
	 */
	private static List<String> perPlayer(Play play, String title, ToIntFunction<Player> value, boolean fewestFirst) {
		if (play.players().isEmpty()) {
			return List.of();
		}
		Comparator<Player> order = Comparator.comparingInt(value);
		List<Player> sorted = play.players().stream().sorted(fewestFirst ? order : order.reversed()).toList();
		List<String> lines = new ArrayList<>();
		lines.add("");
		lines.add(title + ":");
		for (Player player : sorted) {
			lines.add("  " + player.name() + ": " + value.applyAsInt(player));
		}
		return lines;
	}

	/** To one decimal, as shown. */
	public static double round(double value) {
		return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
	}

	/** {@code 63}, {@code 58.5} */
	public static String format(double value) {
		return BigDecimal.valueOf(round(value)).stripTrailingZeros().toPlainString();
	}
}
