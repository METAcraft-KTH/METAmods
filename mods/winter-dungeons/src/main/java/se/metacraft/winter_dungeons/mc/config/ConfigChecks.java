package se.metacraft.winter_dungeons.mc.config;

import com.mojang.serialization.DataResult;
import se.metacraft.winter_dungeons.core.boss.BossParty;
import se.metacraft.winter_dungeons.core.boss.BossSettings;
import se.metacraft.winter_dungeons.core.bridge.BridgeConfig;
import se.metacraft.winter_dungeons.core.config.DifficultySettings;
import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.config.ResourcePackSettings;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawBoard;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawDistances;
import se.metacraft.winter_dungeons.core.jigsaw.JigsawRun;
import se.metacraft.winter_dungeons.core.maze.MazeConfig;
import se.metacraft.winter_dungeons.core.rails.RailsConfig;
import se.metacraft.winter_dungeons.core.room.RoomParty;
import se.metacraft.winter_dungeons.core.room.RoomsConfig;

/**
 * What {@link ConfigCodecs} refuses, with the reason the admin is shown. The upper limits are far beyond anything
 * playable: they catch typos that would stall the server, such as 150 instead of 1.5 times the mobs.
 */
final class ConfigChecks {
	private static final int MOST_SECONDS = 24 * 60 * 60;
	private static final int MOST_MINUTES = 365 * 24 * 60;
	private static final double MOST_TIMES = 100;
	private static final double MOST_MOB_TIMES = 10;
	private static final double MOST_HEALTH_TIMES = 1000;
	private static final int MOST_THINGS = 100;

	private ConfigChecks() {
	}

	static <T> DataResult<T> refuse(String reason) {
		return DataResult.error(() -> reason);
	}

	static DataResult<DungeonsConfig> config(DungeonsConfig config) {
		if (config.countdownSeconds() < 1) {
			return refuse("countdownSeconds must be at least 1");
		}
		if (config.countdownSeconds() > MOST_SECONDS) {
			return refuse("countdownSeconds must be at most " + MOST_SECONDS);
		}
		if (config.cooldownMinutes() < 0) {
			return refuse("cooldownMinutes can't be negative");
		}
		if (config.cooldownMinutes() > MOST_MINUTES) {
			return refuse("cooldownMinutes must be at most " + MOST_MINUTES);
		}
		if (!isIn(config.extraPlayerBonus(), 0, MOST_MOB_TIMES)) {
			return refuse("extraPlayerBonus must be 0 to 10");
		}
		for (Difficulty difficulty : Difficulty.values()) {
			DifficultySettings settings = config.difficulty(difficulty);
			String where = "difficulties." + difficulty.configKey();
			if (!isIn(settings.mobHealth(), 0.01, MOST_TIMES) || !isIn(settings.timeLimit(), 0.01, MOST_TIMES)) {
				return refuse(where + ": mobHealth and timeLimit must be 0.01 to 100");
			}
			if (!isIn(settings.mobDamage(), 0, MOST_TIMES)) {
				return refuse(where + ": mobDamage must be 0 to 100");
			}
			if (!isIn(settings.mobCount(), 0, MOST_MOB_TIMES)) {
				return refuse(where + ": mobCount must be 0 to 10");
			}
		}
		return DataResult.success(config);
	}

	/** Its {@code players}: one row for 1 player, one for 2, ... */
	static DataResult<BossSettings> boss(BossSettings boss) {
		if (!isIn(boss.healthMultiplier(), 0.01, MOST_HEALTH_TIMES) || !isIn(boss.damageMultiplier(), 0, MOST_TIMES)) {
			return refuse("boss: healthMultiplier must be 0.01 to 1000 and damageMultiplier 0 to 100");
		}
		if (boss.players().isEmpty()) {
			return refuse("boss.players needs at least one row");
		}
		for (int row = 0; row < boss.players().size(); row++) {
			BossParty party = boss.players().get(row);
			if (!(party.health() > 0) || party.minions() < 1 || !(party.damage() >= 0)) {
				return refuse("boss.players row " + (row + 1)
						+ ": health must be above 0, minions at least 1 and damage not negative");
			}
			if (party.health() > MOST_HEALTH_TIMES || party.minions() > MOST_THINGS || party.damage() > MOST_TIMES) {
				return refuse("boss.players row " + (row + 1)
						+ ": health must be at most 1000, minions and damage at most 100");
			}
		}
		return DataResult.success(boss);
	}

	static DataResult<ResourcePackSettings> resourcePack(ResourcePackSettings pack) {
		if (pack.port() < 1 || pack.port() > 65535) {
			return refuse("resourcePack.port must be 1 to 65535");
		}
		if (pack.address().isEmpty()) {
			return refuse("resourcePack.address is empty");
		}
		return DataResult.success(pack);
	}

	/** Nothing with which a Run couldn't be finished. */
	static DataResult<RailsConfig> rails(RailsConfig rails) {
		for (Difficulty difficulty : Difficulty.values()) {
			if (!(rails.fuel(difficulty) >= 1 && rails.fuel(difficulty) <= 1000)) {
				return refuse("rooms.rails.fuel." + difficulty.configKey() + " must be 1 to 1000");
			}
		}
		if (!(rails.rails() >= 1 && rails.rails() <= 10)) {
			return refuse("rooms.rails.rails must be 1 to 10");
		}
		if (!(rails.cartSpeed() > 0 && rails.cartSpeed() <= 20)) {
			return refuse("rooms.rails.cartSpeed must be above 0 and at most 20");
		}
		if (rails.returnSeconds() < 0) {
			return refuse("rooms.rails.returnSeconds can't be negative");
		}
		if (!(rails.chestSpacing() >= 2)) {
			return refuse("rooms.rails.chestSpacing must be at least 2");
		}
		return DataResult.success(rails);
	}

	static DataResult<BridgeConfig> bridge(BridgeConfig bridge) {
		if (!(bridge.health() > 0 && bridge.hitboxScale() > 0 && bridge.hitboxScale() <= 16)) {
			return refuse("rooms.bridge: health and hitboxScale must be above 0, hitboxScale at most 16");
		}
		if (!(bridge.damage() >= 0 && bridge.clawDamage() >= 0 && bridge.clawReach() >= 0 && bridge.clawFrom() >= 0
				&& bridge.knockback() >= 0 && bridge.knockbackUp() >= 0 && bridge.aimHeight() >= 0 && bridge.gravity() >= 0
				&& bridge.spread() >= 0 && bridge.mostSpread() >= 0)) {
			return refuse("rooms.bridge: nothing can be negative");
		}
		if (!(bridge.reach() > 0 && bridge.reach() <= 128 && bridge.throwSpeed() >= 0.5 && bridge.throwSpeed() <= 10)) {
			return refuse("rooms.bridge: reach must be above 0 and at most 128, throwSpeed 0.5 to 10");
		}
		if (bridge.barrageTicks() < 1 || bridge.shortestBarrageTicks() < 1) {
			return refuse("rooms.bridge: barrageTicks and shortestBarrageTicks must be at least 1");
		}
		if (!(bridge.wakeDistance() > 0 && bridge.wakeDistance() <= 1000)) {
			return refuse("rooms.bridge.wakeDistance must be above 0 and at most 1000");
		}
		return DataResult.success(bridge);
	}

	static DataResult<MazeConfig> maze(MazeConfig maze) {
		for (Difficulty difficulty : Difficulty.values()) {
			String problem = maze.difficulty(difficulty).problem();
			if (!problem.isEmpty()) {
				return refuse("rooms.maze.difficulties." + difficulty.configKey() + ": " + problem);
			}
		}
		if (maze.roomMobs() < 0 || maze.roomMobs() > MazeConfig.MOST_ROOM_MOBS) {
			return refuse("rooms.maze.roomMobs must be 0 to " + MazeConfig.MOST_ROOM_MOBS);
		}
		if (!(maze.ornamentSpacing() >= 0 && maze.mobSpacing() >= 0 && maze.mobStarterWalk() >= 0 && maze.mobHidden() >= 0)) {
			return refuse("rooms.maze: distances can't be negative");
		}
		if (!(maze.mobRange() > maze.mobHidden() && maze.mobRange() <= 128)) {
			return refuse("rooms.maze.mobRange must be more than mobHidden and at most 128");
		}
		return DataResult.success(maze);
	}

	/** Its {@code players}: one row for 1 player, one for 2, ... */
	static DataResult<RoomsConfig> rooms(RoomsConfig rooms) {
		if (!(rooms.checkpointDamage() >= 0)) {
			return refuse("rooms.checkpointDamage can't be negative");
		}
		if (!(rooms.presentSpacing() >= 0)) {
			return refuse("rooms.presentSpacing can't be negative");
		}
		for (Difficulty difficulty : Difficulty.values()) {
			String where = "rooms.jigsawShuffle." + difficulty.configKey();
			JigsawDistances distances = rooms.jigsaws(difficulty);
			if (!canShuffle(distances.small(), JigsawRun.SMALL_SIZE)) {
				return refuse(where + ".4x4 must be 1 to " + JigsawBoard.mostDistance(JigsawRun.SMALL_SIZE));
			}
			if (!canShuffle(distances.finalJigsaw(), JigsawRun.FINAL_SIZE)) {
				return refuse(where + ".5x5 must be 1 to " + JigsawBoard.mostDistance(JigsawRun.FINAL_SIZE));
			}
		}
		if (rooms.players().isEmpty()) {
			return refuse("rooms.players needs at least one row");
		}
		for (int row = 0; row < rooms.players().size(); row++) {
			RoomParty party = rooms.players().get(row);
			if (party.chests() < 1 || party.ornaments() < 1 || party.presents() < 0 || !(party.snowmanHealth() > 0)
					|| !(party.farthestOrnament() > 0 && party.farthestOrnament() <= 1)) {
				return refuse("rooms.players row " + (row + 1) + ": chests and ornaments must be at least 1, snowmanHealth"
						+ " above 0, farthestOrnament above 0 and at most 1, and presents not negative");
			}
			if (party.chests() > MOST_THINGS || party.ornaments() > MOST_THINGS || party.presents() > MOST_THINGS
					|| party.snowmanHealth() > MOST_HEALTH_TIMES) {
				return refuse("rooms.players row " + (row + 1)
						+ ": chests, ornaments and presents must be at most 100, snowmanHealth at most 1000");
			}
		}
		return DataResult.success(rooms);
	}

	private static boolean isIn(double value, double least, double most) {
		return value >= least && value <= most;
	}

	private static boolean canShuffle(int distance, int size) {
		return distance >= 1 && distance <= JigsawBoard.mostDistance(size);
	}
}
