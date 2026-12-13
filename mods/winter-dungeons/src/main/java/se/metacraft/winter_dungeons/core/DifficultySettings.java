package se.metacraft.winter_dungeons.core;

/** Multipliers one Difficulty applies (SPEC.md section 5). */
public record DifficultySettings(double mobHealth, double mobDamage, double mobCount, double timeLimit) {
}
