package se.metacraft.winter_dungeons.core.sound;

/**
 * Every moment that plays a sound (SPEC.md section 13, Sounds), with its key in the {@code sounds} section of
 * {@code config/dungeons.json} and its default vanilla sound. Rows of the spec table with two sounds
 * ("click + chime", "whoosh + goat horn", "heavy hit + bell") are two moments, so each can be tuned or disabled.
 */
public enum SoundMoment {
	/** Lectern menu opens: page turn (the player). */
	BOARD_OPEN("boardOpen", "minecraft:item.book.page_turn", 1.0, 1.0),
	/** Difficulty selected, part 1: click, higher for harder (zone). */
	DIFFICULTY_CLICK("difficultyClick", "minecraft:ui.button.click", 0.5, 1.0),
	/** Difficulty selected, part 2: chime, higher for harder (zone). */
	DIFFICULTY_CHIME("difficultyChime", "minecraft:block.note_block.chime", 1.0, 1.0),
	/** Countdown starts: soft chime (zone). */
	COUNTDOWN_START("countdownStart", "minecraft:block.amethyst_block.chime", 1.0, 1.0),
	/** Each of the last 5 s: chime rising a whole tone per second from this pitch (zone). */
	COUNTDOWN_FINAL("countdownFinal", "minecraft:block.note_block.chime", 0.8, 1.0),
	/** Countdown becomes blocked by restricted items: low note, once per block (zone). */
	COUNTDOWN_BLOCKED("countdownBlocked", "minecraft:block.note_block.bass", 1.0, 0.5),
	/** Teleport into the Run, part 1: whoosh (Participants). */
	RUN_TELEPORT("runTeleport", "minecraft:entity.enderman.teleport", 1.0, 1.0),
	/** Teleport into the Run, part 2: goat horn (Participants). */
	RUN_HORN("runHorn", "minecraft:item.goat_horn.sound.0", 1.0, 1.0),
	/** A Trigger fires: evoker summoning rumble (Participants near it). */
	TRIGGER_FIRED("triggerFired", "minecraft:entity.evoker.prepare_summon", 1.0, 1.0),
	/** The Boss spawns: wither spawn roar (Participants). */
	BOSS_SPAWN("bossSpawn", "minecraft:entity.wither.spawn", 0.7, 1.0),
	/** A Participant falls, part 1: heavy hit (all Participants). */
	PARTICIPANT_FELL_HIT("participantFellHit", "minecraft:item.mace.smash_ground_heavy", 1.0, 1.0),
	/** A Participant falls, part 2: low bell (all Participants). */
	PARTICIPANT_FELL_BELL("participantFellBell", "minecraft:block.note_block.bell", 1.0, 0.6),
	/** 1 minute left: bell, once (Participants). */
	ONE_MINUTE_LEFT("oneMinuteLeft", "minecraft:block.bell.use", 1.0, 1.0),
	/** Each of the last 10 s: tick (Participants). */
	LAST_TEN_SECONDS("lastTenSeconds", "minecraft:block.note_block.hat", 0.8, 1.0),
	/** Victory: challenge-complete fanfare (Participants). */
	VICTORY("victory", "minecraft:ui.toast.challenge_complete", 1.0, 1.0),
	/** Time's up: low descending tone (Participants). */
	TIME_UP("timeUp", "minecraft:block.beacon.deactivate", 1.0, 0.7),
	/** Defeated: low descending tone (Participants). */
	DEFEATED("defeated", "minecraft:block.beacon.deactivate", 1.0, 0.7),
	/** Run cancelled by {@code stop}: single low note (online Participants). */
	RUN_CANCELLED("runCancelled", "minecraft:block.note_block.didgeridoo", 1.0, 0.5),
	/** Room 1: the cart loads at a station (Participants near it). */
	RAILS_STATION("railsStation", "minecraft:block.blastfurnace.fire_crackle", 1.5, 1.0),
	/** Room 1: the cart returns to its last station (Participants near it). */
	RAILS_RETURNED("railsReturned", "minecraft:block.fire.extinguish", 0.6, 1.0),
	/** Room 1: somebody turns the cart around (Participants near it). */
	RAILS_TURNED("railsTurned", "minecraft:block.lever.click", 1.0, 0.8),
	/** Room 1: the cart blows up the Gate (Participants near it or the Gate). */
	RAILS_GATE("railsGate", "minecraft:entity.generic.explode", 4.0, 0.9),
	/** Room 2: a snowman begins a barrage (Participants near it; so are the next three). */
	SNOWMAN_BARRAGE("snowmanBarrage", "minecraft:entity.snow_golem.ambient", 3.0, 0.5),
	/** Room 2: a snowman throws. */
	SNOWMAN_THROW("snowmanThrow", "minecraft:entity.snow_golem.shoot", 3.0, 0.6),
	/** Room 2: a snowman claws somebody. */
	SNOWMAN_CLAW("snowmanClaw", "minecraft:entity.player.attack.strong", 1.0, 0.8),
	/** Room 2: a projectile bounces off a snowman. */
	SNOWMAN_IMMUNE("snowmanImmune", "minecraft:block.anvil.land", 3.0, 1.7),
	/** Room 2: a jigsaw's tile is selected (Participants near the board, as for all of a jigsaw's sounds). */
	JIGSAW_SELECTED("jigsawSelected", "minecraft:entity.item_frame.rotate_item", 1.0, 1.2),
	/** Room 2: a tile is let go. */
	JIGSAW_RELEASED("jigsawReleased", "minecraft:entity.item_frame.rotate_item", 1.0, 0.8),
	/** Room 2: somebody else has selected the tile. */
	JIGSAW_TAKEN("jigsawTaken", "minecraft:block.vault.insert_item_fail", 1.0, 1.0),
	/** Room 2: the final jigsaw is still locked. */
	JIGSAW_LOCKED("jigsawLocked", "minecraft:block.chest.locked", 1.0, 1.0),
	/** Room 2: two tiles are swapped. */
	JIGSAW_SWAPPED("jigsawSwapped", "minecraft:block.wood.place", 1.0, 1.0),
	/** Room 2: a jigsaw is solved. */
	JIGSAW_SOLVED("jigsawSolved", "minecraft:entity.player.levelup", 1.5, 1.2),
	/** Room 2: the final jigsaw is unlocked. */
	JIGSAW_UNLOCKED("jigsawUnlocked", "minecraft:block.beacon.activate", 1.5, 1.2),
	/** Room 4: ornaments are hung on the tree (Participants near whoever does it). */
	ORNAMENTS_TURNED_IN("ornamentsTurnedIn", "minecraft:block.amethyst_block.chime", 2.0, 1.2),
	/** Room 4: all ornaments are on the tree (Participants near whoever hung the last). */
	ORNAMENTS_COMPLETE("ornamentsComplete", "minecraft:entity.player.levelup", 2.0, 0.8),
	/** A present is collected (Participants near it). */
	PRESENT_COLLECTED("presentCollected", "minecraft:entity.player.levelup", 0.8, 1.8),
	/** Presents are put under the tree (Participants near whoever does it). */
	PRESENTS_TURNED_IN("presentsTurnedIn", "minecraft:entity.player.levelup", 1.5, 1.4),
	/** Loot ceremony: the chests are ready for the next one (Participants near them, as for the rest of it). */
	LOOT_TURN("lootTurn", "minecraft:block.bell.use", 1.0, 1.4),
	/** Loot ceremony: the chosen chests build up; each note higher than the one before. */
	LOOT_BUILD_UP("lootBuildUp", "minecraft:block.note_block.chime", 1.5, 0.6),
	/** Loot ceremony: the chosen chests are open. */
	LOOT_OPENED("lootOpened", "minecraft:entity.player.levelup", 1.5, 1.0),
	/** Loot ceremony: the others open. */
	LOOT_OTHERS("lootOthers", "minecraft:block.note_block.pling", 1.0, 0.7);

	private final String configKey;
	private final Sound defaultSound;

	SoundMoment(String configKey, String id, double volume, double pitch) {
		this.configKey = configKey;
		this.defaultSound = new Sound(id, volume, pitch);
	}

	/** Key in the {@code sounds} section, e.g. {@code boardOpen}. */
	public String configKey() {
		return configKey;
	}

	public Sound defaultSound() {
		return defaultSound;
	}

	public static java.util.Optional<SoundMoment> fromConfigKey(String key) {
		for (SoundMoment moment : values()) {
			if (moment.configKey.equals(key)) {
				return java.util.Optional.of(moment);
			}
		}
		return java.util.Optional.empty();
	}
}
