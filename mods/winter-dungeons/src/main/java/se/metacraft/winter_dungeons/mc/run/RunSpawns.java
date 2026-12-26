package se.metacraft.winter_dungeons.mc.run;

import se.metacraft.winter_dungeons.core.boss.BossScaling;
import se.metacraft.winter_dungeons.core.boss.MobScaling;
import se.metacraft.winter_dungeons.core.run.RunTriggers;

/**
 * What one active Run needs for spawning, fixed at Run start: its Triggers (copied from the setup) and its
 * mob and Boss scaling (from the config, difficulty and party size at start).
 */
public record RunSpawns(RunTriggers triggers, MobScaling scaling, BossScaling boss) {
}
