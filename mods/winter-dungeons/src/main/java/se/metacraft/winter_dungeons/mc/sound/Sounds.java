package se.metacraft.winter_dungeons.mc.sound;

import se.metacraft.winter_dungeons.core.run.Run;
import se.metacraft.winter_dungeons.core.sound.Sound;
import se.metacraft.winter_dungeons.core.sound.SoundCue;
import se.metacraft.winter_dungeons.core.sound.SoundMoment;
import se.metacraft.winter_dungeons.core.sound.SoundSettings;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.DungeonsServer;
import se.metacraft.winter_dungeons.mc.run.Participants;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Plays the configured sound of a {@link SoundCue} (SPEC.md section 13) to specific players only: each gets their
 * own {@link ClientboundSoundPacket}, at their own position or where it comes from, so nobody else nearby hears it. Which moments and
 * when are decided in the rules core ({@code QueueSounds}, {@code RunTimerSounds}, {@code SoundCue}).
 */
public final class Sounds {
	private Sounds() {
	}

	/** Whether a sound id such as {@code minecraft:block.bell.use} is in the game's sound registry. */
	public static boolean exists(String id) {
		Identifier identifier = Identifier.tryParse(id);
		return identifier != null && BuiltInRegistries.SOUND_EVENT.containsKey(identifier);
	}

	public static void play(ServerPlayer player, SoundMoment moment) {
		play(List.of(player), SoundCue.of(moment));
	}

	public static void play(Collection<ServerPlayer> players, SoundMoment moment) {
		play(players, SoundCue.of(moment));
	}

	/** Plays the cue to each of these players (nothing if its moment is disabled). */
	public static void play(Collection<ServerPlayer> players, SoundCue cue) {
		DungeonsServer state = DungeonsServer.current();
		if (state == null || players.isEmpty()) {
			return;
		}
		state.config().sounds().play(cue).ifPresent(sound -> event(sound).ifPresent(event -> players.forEach(player ->
				send(player, sound, event, player.getX(), player.getY(), player.getZ()))));
	}

	/** Plays the moment at a place: to the Run's audience ({@link Participants#audience}) near enough to hear it there. */
	public static void playAt(ServerLevel level, double x, double y, double z, Run run, SoundMoment moment) {
		playAt(level, x, y, z, run, SoundCue.of(moment));
	}

	public static void playAt(ServerLevel level, double x, double y, double z, Run run, SoundCue cue) {
		DungeonsServer.get().config().sounds().play(cue).ifPresent(sound -> event(sound).ifPresent(event -> {
			for (ServerPlayer player : Participants.audience(level.getServer(), run)) {
				if (player.level() == level && player.distanceToSqr(x, y, z) <= sound.range() * sound.range()) {
					send(player, sound, event, x, y, z);
				}
			}
		}));
	}

	private static Optional<Holder.Reference<SoundEvent>> event(Sound sound) {
		return Optional.ofNullable(Identifier.tryParse(sound.id())).flatMap(BuiltInRegistries.SOUND_EVENT::get);
	}

	private static void send(ServerPlayer player, Sound sound, Holder<SoundEvent> event, double x, double y, double z) {
		player.connection.send(new ClientboundSoundPacket(event, SoundSource.MASTER, x, y, z, (float) sound.volume(),
				(float) sound.pitch(), player.getRandom().nextLong()));
	}

	/** At boot: every default sound id must exist in this game version's sound registry. */
	public static void checkDefaults() {
		List<String> missing = SoundSettings.defaults().enabledIds().stream().filter(id -> !exists(id)).toList();
		if (missing.isEmpty()) {
			DungeonsMod.LOGGER.info("All {} default sound ids ({} moments) resolve", SoundSettings.defaults().enabledIds().size(),
					SoundMoment.values().length);
		} else {
			DungeonsMod.LOGGER.error("Default sounds missing from the sound registry: {}", missing);
		}
	}
}
