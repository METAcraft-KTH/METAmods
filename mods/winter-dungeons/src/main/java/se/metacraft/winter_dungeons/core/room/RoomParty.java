package se.metacraft.winter_dungeons.core.room;

import se.metacraft.winter_dungeons.core.boss.MobScaling;

/**
 * How the Rooms are balanced for one party size (SPEC.md section 16). Mobs scale as everywhere ({@link MobScaling}).
 *
 * @param chests           rail chests in Room 1
 * @param snowmanHealth    health multiplier of Room 2's snowmen
 * @param ornaments        ornaments in Room 4
 * @param farthestOrnament how far the farthest ornament is, as a share of the maze's longest way (0 to 1)
 * @param presents         presents per Room
 */
public record RoomParty(int chests, double snowmanHealth, int ornaments, double farthestOrnament, int presents) {
}
