package se.metacraft.winter_dungeons.core.dungeon;

import se.metacraft.winter_dungeons.core.geometry.Point;

/** Where the Boss spawns when {@code trigger} fires (SPEC.md sections 1 and 7). One per Dungeon. */
public record BossPoint(String trigger, Point position) {
}
