package se.metacraft.winter_dungeons.core.board;

import se.metacraft.winter_dungeons.core.config.DifficultySettings;
import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.dungeon.Dungeon;
import se.metacraft.winter_dungeons.core.run.Runs;
import se.metacraft.winter_dungeons.core.util.Clock;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * What the Difficulty Board's 9x3 chest menu shows (SPEC.md section 3, prototype variant A). The Minecraft
 * layer turns this into items: wool per difficulty, the spectating toggle under them, grey panes elsewhere, the info
 * Book in slot 26.
 *
 * @param extraPlayerNote e.g. {@code +50% per extra player}, after the mob count multiplier
 * @param spectators      whether others may spectate the next Run
 */
public record BoardMenu(String title, List<Option> options, String extraPlayerNote, boolean spectators,
		Info info) {
	public static final int ROWS = 3;
	public static final int SIZE = ROWS * 9;
	public static final int SPECTATORS_SLOT = 22;
	public static final int INFO_SLOT = 26;

	/**
	 * One difficulty's wool.
	 *
	 * @param timeLimit this Dungeon's time limit on that difficulty, {@code m:ss}
	 */
	public record Option(int slot, Difficulty difficulty, String mobHealth, String mobDamage, String mobCount,
			String timeLimit, boolean selected) {
	}

	/** The info Book: the Dungeon, its current difficulty and the counted players in its Queue Zone. */
	public record Info(String dungeonName, Difficulty selected, List<String> playersInZone, OptionalInt maxPlayers) {
		public Info {
			playersInZone = List.copyOf(playersInZone);
		}
	}

	public BoardMenu {
		options = List.copyOf(options);
	}

	/** The title before the Dungeon's name: {@code Choose Difficulty – Winter}. */
	public static final String TITLE_LABEL = "Choose Difficulty – ";

	private static final int[] OPTION_SLOTS = {11, 13, 15};

	public static BoardMenu of(Dungeon dungeon, Difficulty selected, boolean spectators, DungeonsConfig config,
			List<String> playersInZone) {
		List<Option> options = new ArrayList<>();
		DifficultySettings normal = config.difficulty(Difficulty.NORMAL);
		for (Difficulty difficulty : Difficulty.values()) {
			DifficultySettings settings = config.difficulty(difficulty);
			options.add(new Option(OPTION_SLOTS[difficulty.ordinal()], difficulty,
					times(settings.mobHealth(), normal.mobHealth()), times(settings.mobDamage(), normal.mobDamage()),
					times(settings.mobCount(), normal.mobCount()),
					Clock.format(Runs.timeLimitTicks(dungeon, difficulty, config, playersInZone.size())),
					difficulty == selected));
		}
		String extra = "+" + number(config.extraPlayerBonus() * 100) + "% per extra player";
		return new BoardMenu(TITLE_LABEL + dungeon.displayName(), options, extra, spectators,
				new Info(dungeon.displayName(), selected, playersInZone, dungeon.maxPlayers()));
	}

	public Optional<Difficulty> difficultyAt(int slot) {
		return options.stream().filter(o -> o.slot() == slot).map(Option::difficulty).findFirst();
	}

	/**
	 * A multiplier as shown, measured against Normal's (user, 2026-12-12): Normal is {@code ×1}, Easy below it such as
	 * {@code ×0.67}, Hard above it such as {@code ×1.33}. Only the display changes; the config's multipliers apply as
	 * they are.
	 */
	private static String times(double multiplier, double normal) {
		double shown = normal > 0 ? multiplier / normal : multiplier;
		return "×" + number(BigDecimal.valueOf(shown).setScale(2, java.math.RoundingMode.HALF_UP).doubleValue());
	}

	private static String number(double value) {
		return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
	}
}
