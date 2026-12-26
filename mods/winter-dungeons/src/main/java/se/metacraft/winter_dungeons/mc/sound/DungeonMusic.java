package se.metacraft.winter_dungeons.mc.sound;

import se.metacraft.winter_dungeons.core.geometry.BlockBox;
import se.metacraft.winter_dungeons.core.room.Room;
import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.run.RunRooms;
import se.metacraft.winter_dungeons.core.sound.Song;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.boss.ArenaEntrance;
import se.metacraft.winter_dungeons.mc.run.Participants;
import se.metacraft.winter_dungeons.mc.run.RunController;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Note block music for Participants (user, 2026-12-11; SPEC.md section 18): a carol for each part of the dungeon, played
 * to each of them where they are, in a loop, as "Jukebox/Note Blocks" sounds (players set how loud). It starts again
 * from the top when they come into another part.
 */
public final class DungeonMusic {
	/** The parts of the dungeon, each with its song in {@code /dungeons/music/}. */
	enum Part {
		VILLAGE, CASTLE, MAZE, BOSS;

		String file() {
			return "/dungeons/music/" + name().toLowerCase(Locale.ROOT) + ".txt";
		}
	}

	private record Playing(UUID run, Part part, int tick) {
	}

	private static final Map<String, Holder<SoundEvent>> SOUNDS = Map.ofEntries(
			Map.entry("harp", SoundEvents.NOTE_BLOCK_HARP), Map.entry("bass", SoundEvents.NOTE_BLOCK_BASS),
			Map.entry("basedrum", SoundEvents.NOTE_BLOCK_BASEDRUM), Map.entry("snare", SoundEvents.NOTE_BLOCK_SNARE),
			Map.entry("hat", SoundEvents.NOTE_BLOCK_HAT), Map.entry("bell", SoundEvents.NOTE_BLOCK_BELL),
			Map.entry("flute", SoundEvents.NOTE_BLOCK_FLUTE), Map.entry("chime", SoundEvents.NOTE_BLOCK_CHIME),
			Map.entry("guitar", SoundEvents.NOTE_BLOCK_GUITAR), Map.entry("xylophone", SoundEvents.NOTE_BLOCK_XYLOPHONE),
			Map.entry("iron_xylophone", SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE),
			Map.entry("cow_bell", SoundEvents.NOTE_BLOCK_COW_BELL), Map.entry("didgeridoo", SoundEvents.NOTE_BLOCK_DIDGERIDOO),
			Map.entry("bit", SoundEvents.NOTE_BLOCK_BIT), Map.entry("banjo", SoundEvents.NOTE_BLOCK_BANJO),
			Map.entry("pling", SoundEvents.NOTE_BLOCK_PLING));
	private static final Map<Part, Song> SONGS = new EnumMap<>(Part.class);
	private static final Map<UUID, Playing> PLAYING = new HashMap<>();
	/** A little quieter than a note block next to you. */
	private static final float LOUDNESS = 0.6f;

	private DungeonMusic() {
	}

	/** Call once per server tick. */
	public static void tick(MinecraftServer server) {
		DungeonsServer state = DungeonsServer.get();
		Set<UUID> listening = new HashSet<>();
		for (Run run : state.runs().all()) {
			RunRooms rooms = state.runRooms().get(run.id());
			if (rooms == null || state.runs().isLooting(run.id())) {
				continue; // the loot ceremony has sounds of its own
			}
			for (ServerPlayer player : Participants.audience(server, run)) {
				listening.add(player.getUUID());
				Part part = partOf(state, run, rooms, player);
				Playing before = PLAYING.get(player.getUUID());
				Playing now = before == null || !before.run().equals(run.id()) || before.part() != part
						? new Playing(run.id(), part, 0) : new Playing(run.id(), part, before.tick() + 1);
				PLAYING.put(player.getUUID(), now);
				song(part).ifPresent(song -> play(player, song, now.tick()));
			}
		}
		PLAYING.keySet().retainAll(listening);
	}

	/** Which part of the dungeon the player is in, as far as the music goes. */
	private static Part partOf(DungeonsServer state, Run run, RunRooms rooms, ServerPlayer player) {
		if (state.bosses().containsKey(run.id()) || ArenaEntrance.isWatching(player)) {
			return Part.BOSS;
		}
		if (rooms.has(Room.RAILS) && !rooms.isCleared(Room.RAILS)) {
			return Part.VILLAGE;
		}
		String dimension = RunController.dimensionOf(player);
		boolean inMaze = rooms.maze().map(maze -> {
			var settings = maze.plan().settings();
			BlockBox arena = settings.arenaBox();
			if (arena != null && arena.contains(dimension, player.getX(), player.getY(), player.getZ())) {
				return false;
			}
			return settings.areas().stream().anyMatch(box -> box.contains(dimension, player.getX(), player.getY(),
					player.getZ()));
		}).orElse(false);
		boolean inArena = rooms.maze().map(maze -> maze.plan().settings().arenaBox()).map(box -> box.contains(dimension,
				player.getX(), player.getY(), player.getZ())).orElse(false);
		return inArena ? Part.BOSS : inMaze ? Part.MAZE : Part.CASTLE;
	}

	private static void play(ServerPlayer player, Song song, int tick) {
		if (tick % song.ticksPerStep() != 0) {
			return;
		}
		List<Song.Note> notes = song.at(tick / song.ticksPerStep());
		for (Song.Note note : notes) {
			Holder<SoundEvent> sound = SOUNDS.get(note.instrument());
			player.connection.send(new ClientboundSoundPacket(sound, SoundSource.RECORDS, player.getX(), player.getEyeY(),
					player.getZ(), note.volume() * LOUDNESS, note.pitch(), player.getRandom().nextLong()));
		}
	}

	private static synchronized Optional<Song> song(Part part) {
		if (!SONGS.containsKey(part)) {
			try (InputStream in = DungeonMusic.class.getResourceAsStream(part.file())) {
				SONGS.put(part, in == null ? null : Song.parse(new InputStreamReader(in, StandardCharsets.UTF_8)));
				if (in == null) {
					DungeonsMod.LOGGER.error("The song {} is missing", part.file());
				}
			} catch (Exception e) {
				DungeonsMod.LOGGER.error("Can't read the song {}", part.file(), e);
				SONGS.put(part, null);
			}
		}
		return Optional.ofNullable(SONGS.get(part));
	}
}
