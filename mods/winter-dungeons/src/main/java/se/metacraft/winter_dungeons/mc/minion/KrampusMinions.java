package se.metacraft.winter_dungeons.mc.minion;

import se.metacraft.winter_dungeons.core.boss.MinionKind;
import se.metacraft.winter_dungeons.core.boss.MobScaling;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.mc.run.RunMobs;
import se.metacraft.winter_dungeons.mc.run.RunScores;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;

import java.util.Optional;
import java.util.UUID;

/** Makes the Naughty Sack's contents, and the maze's minions. They are Run mobs that vanish when the Run ends. */
public final class KrampusMinions {
	/** On every minion, next to its Run tags. */
	public static final String TAG = "dungeons.krampus_minion";

	private KrampusMinions() {
	}

	/** Summons one minion, or empty if vanilla refused it (Peaceful). {@code strong}: the Krampusnacht kind. */
	public static Optional<KrampusMinion> summon(ServerLevel level, MinionHost host, MinionKind kind, boolean strong, Point at,
			UUID runId, MobScaling scaling) {
		return summon(level, host, kind, strong, at, runId, scaling, false);
	}

	/** @param counted whether its death counts for the Run's rank (the maze's do; the Boss' summons don't) */
	public static Optional<KrampusMinion> summon(ServerLevel level, MinionHost host, MinionKind kind, boolean strong, Point at,
			UUID runId, MobScaling scaling, boolean counted) {
		KrampusMinion minion = switch (kind) {
			case ELF -> new MinionElf(level, host, strong);
			case SNOWMAN -> new MinionSnowman(level, host, strong);
			case SOLDIER -> new MinionSoldier(level, host, strong);
			case REINDEER -> new MinionReindeer(level, host, strong);
			case CAROLER -> new MinionCaroler(level, host, strong);
		};
		minion.addTag(TAG);
		if (counted) {
			RunScores.counted(minion);
		}
		if (RunMobs.spawn(level, minion, at, runId, 1, scaling.damage()).isEmpty()) {
			return Optional.empty();
		}
		minion.appear(level);
		return Optional.of(minion);
	}

	public static void set(LivingEntity entity, Holder<Attribute> attribute, double base) {
		AttributeInstance instance = entity.getAttribute(attribute);
		if (instance != null) {
			instance.setBaseValue(base);
		}
	}
}
