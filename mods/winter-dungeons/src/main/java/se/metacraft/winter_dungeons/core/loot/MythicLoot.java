package se.metacraft.winter_dungeons.core.loot;

import se.metacraft.winter_dungeons.core.score.Rank;

import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * The loot ceremony's highest tier, above {@link SkinLoot.Tier#TOP} (SPEC.md section 21; user, 2026-12-13): the mod's
 * own custom items, only for ranks S and S+. Every chest rolls for it first; without one it holds a skin or normal loot.
 */
public final class MythicLoot {
	/** Paths of the items' ids; all are equally likely. */
	public static final List<String> ITEMS = List.of("elf_scythe", "snowball_launcher", "santas_elf_pickaxe", "santas_elf_axe");

	private MythicLoot() {
	}

	/** In percent: how likely a chest holds one; a little likelier in a copper chest ({@link CopperChests}). */
	public static int chance(Rank rank, boolean lucky) {
		return switch (rank) {
			case S_PLUS -> lucky ? 19 : 15;
			case S -> lucky ? 9 : 7;
			case A, B, C, D -> 0;
		};
	}

	/** The item in one chest; empty if it holds something of a lower tier. */
	public static Optional<String> roll(Rank rank, boolean lucky, Random random) {
		return random.nextInt(100) < chance(rank, lucky) ? Optional.of(ITEMS.get(random.nextInt(ITEMS.size()))) : Optional.empty();
	}
}
