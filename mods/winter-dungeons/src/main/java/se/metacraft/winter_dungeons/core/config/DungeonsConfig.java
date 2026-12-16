package se.metacraft.winter_dungeons.core.config;

import se.metacraft.winter_dungeons.core.boss.BossSettings;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.room.RoomsConfig;
import se.metacraft.winter_dungeons.core.run.SpectatorMode;
import se.metacraft.winter_dungeons.core.sound.SoundSettings;
import se.metacraft.winter_dungeons.core.util.ColourSchemes;

import java.util.EnumMap;
import java.util.Map;

/**
 * Shared settings from {@code config/dungeons.json} (SPEC.md sections 5 and 10).
 *
 * @param countdownSeconds Queue Zone countdown length
 * @param extraPlayerBonus added per extra Participant to mob count (0.5 = +50%)
 * @param spectatorMode    how fallen Participants spectate
 * @param schemes          the colour schemes Dungeons can use (SPEC.md section 13)
 * @param sounds           the sound of each moment (SPEC.md section 13)
 * @param resourcePack     how players get the Boss' resource pack (SPEC.md section 15)
 * @param rooms            the Rooms' numbers (SPEC.md section 16)
 * @param cooldownMinutes  how long players wait after a Run before they can play that Dungeon again; 0 = not at all
 */
public record DungeonsConfig(int countdownSeconds, double extraPlayerBonus,
		Map<Difficulty, DifficultySettings> difficulties, BossSettings boss, SpectatorMode spectatorMode,
		ColourSchemes schemes, SoundSettings sounds, ResourcePackSettings resourcePack, RoomsConfig rooms,
		int cooldownMinutes) {
	public static final int DEFAULT_COOLDOWN_MINUTES = 5;

	public DungeonsConfig {
		difficulties = Map.copyOf(difficulties);
	}

	/** With the default Rooms and cooldown. */
	public DungeonsConfig(int countdownSeconds, double extraPlayerBonus,
			Map<Difficulty, DifficultySettings> difficulties, BossSettings boss, SpectatorMode spectatorMode,
			ColourSchemes schemes, SoundSettings sounds, ResourcePackSettings resourcePack) {
		this(countdownSeconds, extraPlayerBonus, difficulties, boss, spectatorMode, schemes, sounds, resourcePack,
				RoomsConfig.defaults(), DEFAULT_COOLDOWN_MINUTES);
	}

	/** With the default resource pack settings. */
	public DungeonsConfig(int countdownSeconds, double extraPlayerBonus,
			Map<Difficulty, DifficultySettings> difficulties, BossSettings boss, SpectatorMode spectatorMode,
			ColourSchemes schemes, SoundSettings sounds) {
		this(countdownSeconds, extraPlayerBonus, difficulties, boss, spectatorMode, schemes, sounds,
				ResourcePackSettings.DEFAULT);
	}

	/** With the default sounds. */
	public DungeonsConfig(int countdownSeconds, double extraPlayerBonus,
			Map<Difficulty, DifficultySettings> difficulties, BossSettings boss, SpectatorMode spectatorMode,
			ColourSchemes schemes) {
		this(countdownSeconds, extraPlayerBonus, difficulties, boss, spectatorMode, schemes, SoundSettings.defaults());
	}

	/** With the shipped colour schemes. */
	public DungeonsConfig(int countdownSeconds, double extraPlayerBonus,
			Map<Difficulty, DifficultySettings> difficulties, BossSettings boss, SpectatorMode spectatorMode) {
		this(countdownSeconds, extraPlayerBonus, difficulties, boss, spectatorMode, ColourSchemes.shipped());
	}

	public static DungeonsConfig defaults() {
		Map<Difficulty, DifficultySettings> table = new EnumMap<>(Difficulty.class);
		table.put(Difficulty.EASY, new DifficultySettings(1.0, 1.0, 1.0, 1.0));
		table.put(Difficulty.NORMAL, new DifficultySettings(1.5, 1.25, 1.5, 1.0));
		table.put(Difficulty.HARD, new DifficultySettings(2.0, 1.5, 2.0, 1.0));
		return new DungeonsConfig(15, 0.5, table, new BossSettings(5.0, 1.5), SpectatorMode.LOCK);
	}

	public DifficultySettings difficulty(Difficulty difficulty) {
		return difficulties.get(difficulty);
	}
}
