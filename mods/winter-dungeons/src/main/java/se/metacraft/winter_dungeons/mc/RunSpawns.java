package se.metacraft.winter_dungeons.mc;

import se.metacraft.winter_dungeons.core.BossScaling;
import se.metacraft.winter_dungeons.core.MobScaling;
import se.metacraft.winter_dungeons.core.RunTriggers;

/**
 * What one active Run needs for spawning, fixed at Run start: its Triggers (copied from the setup) and its
 * mob and Boss scaling (from the config, difficulty and party size at start).
 */
record RunSpawns(RunTriggers triggers, MobScaling scaling, BossScaling boss) {
}
