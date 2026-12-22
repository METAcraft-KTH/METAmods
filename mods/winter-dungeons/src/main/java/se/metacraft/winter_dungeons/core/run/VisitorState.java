package se.metacraft.winter_dungeons.core.run;

import se.metacraft.winter_dungeons.core.geometry.Point;

import java.util.UUID;

/**
 * What is saved on the player data of somebody who watches a Run without being in it (SPEC.md section 25): enough to
 * put them back, also when the server stopped meanwhile. Cleared once they are back.
 *
 * @param savedMode game mode before spectating
 * @param back      where they stood
 */
public record VisitorState(UUID runId, PlayerMode savedMode, Point back) {
}
