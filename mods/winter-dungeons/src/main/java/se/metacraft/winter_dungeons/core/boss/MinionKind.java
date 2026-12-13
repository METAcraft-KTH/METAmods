package se.metacraft.winter_dungeons.core.boss;

import se.metacraft.winter_dungeons.core.maze.MazePlaces;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.IntUnaryOperator;

/** What can come out of Krampus' Naughty Sack, before the Run's scaling. */
public enum MinionKind {
	/** Fast attacker: Dagger Frenzy, Present Bomb. */
	ELF("evil_elf", "Evil Elf", 18, 8.1, 0.41, 0.78, 0.1, 3),
	/** Ranged: Snowball Barrage, Frozen Ground. */
	SNOWMAN("evil_snowman", "Evil Snowman", 24, 10.8, 0.29, 1.2, 0.3, 2),
	/** Tank: Bayonet Charge, Defensive Formation. */
	SOLDIER("toy_soldier", "Toy Soldier", 34, 13.5, 0.28, 1.4, 0.6, 2),
	/** Heavy: Antler Gore, Stampede. */
	REINDEER("cursed_reindeer", "Cursed Reindeer", 42, 17.55, 0.33, 1.5, 0.7, 1),
	/** Support: Cursed Carol, Screeching Note. */
	CAROLER("cursed_caroler", "Cursed Caroler", 22, 9.45, 0.28, 1.15, 0.2, 1);

	/** Krampusnacht minions: health, damage and size compared to the normal ones. */
	public static final double STRONG_HEALTH = 1.2;
	public static final double STRONG_DAMAGE = 1.3;
	public static final float STRONG_SIZE = 1.15f;

	/** However many come, never more snowmen than this: their snowballs would be everywhere. */
	private static final int MOST_SNOWMEN = 3;

	/** Of the hitbox, in blocks, before its scale. */
	private static final double WIDTH = 0.6;
	private static final double HEIGHT = 1.95;

	private final String rig;
	private final String displayName;
	private final double health;
	private final double damage;
	private final double speed;
	private final double hitboxScale;
	private final double knockbackResistance;
	private final int mostAlive;

	MinionKind(String rig, String displayName, double health, double damage, double speed, double hitboxScale,
			double knockbackResistance, int mostAlive) {
		this.rig = rig;
		this.displayName = displayName;
		this.health = health;
		this.damage = damage;
		this.speed = speed;
		this.hitboxScale = hitboxScale;
		this.knockbackResistance = knockbackResistance;
		this.mostAlive = mostAlive;
	}

	public String rig() {
		return rig;
	}

	/** Among mob types: {@code dungeons:evil_elf}. */
	public String id() {
		return "dungeons:" + rig;
	}

	public static Optional<MinionKind> ofId(String id) {
		return Arrays.stream(values()).filter(kind -> kind.id().equals(id)).findFirst();
	}

	/** How often it appears in a maze compared to the others, unless an admin says otherwise. */
	public int mazeWeight() {
		return switch (this) {
			case ELF -> 4;
			case SNOWMAN, SOLDIER -> 3;
			case CAROLER -> 2;
			case REINDEER -> 1;
		};
	}

	/** The room it needs to appear; a reindeer is much longer than its hitbox. */
	public MazePlaces.MobSize size() {
		return new MazePlaces.MobSize(this == REINDEER ? 2.5 : WIDTH * hitboxScale, HEIGHT * hitboxScale);
	}

	public String displayName() {
		return displayName;
	}

	public double health() {
		return health;
	}

	public double damage() {
		return damage;
	}

	/** Movement speed attribute. */
	public double speed() {
		return speed;
	}

	/** Scale of the 0.6 x 1.95 hitbox. */
	public double hitboxScale() {
		return hitboxScale;
	}

	public double knockbackResistance() {
		return knockbackResistance;
	}

	/**
	 * Who comes out of the sack: random, but mixed. A kind that is already in this squad, or has enough alive,
	 * only comes when no other is left.
	 *
	 * @param alive  kinds of the minions alive now
	 * @param random random whole number from 0 up to (not including) its argument
	 */
	public static List<MinionKind> squad(int count, Collection<MinionKind> alive, IntUnaryOperator random) {
		List<MinionKind> squad = new ArrayList<>();
		while (squad.size() < count) {
			List<MinionKind> options = new ArrayList<>();
			for (MinionKind kind : values()) {
				long there = alive.stream().filter(k -> k == kind).count();
				if (!squad.contains(kind) && there < kind.mostAlive) {
					options.add(kind);
				}
			}
			if (options.isEmpty()) {
				long snowmen = squad.stream().filter(k -> k == SNOWMAN).count()
						+ alive.stream().filter(k -> k == SNOWMAN).count();
				options = snowmen < MOST_SNOWMEN ? List.of(ELF, SOLDIER, SNOWMAN) : List.of(ELF, SOLDIER);
			}
			squad.add(options.get(random.applyAsInt(options.size())));
		}
		return squad;
	}
}
