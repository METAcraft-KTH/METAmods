package se.metacraft.winter_dungeons.core.sound;

import se.metacraft.winter_dungeons.core.dungeon.DungeonException;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The {@code sounds} section of {@code config/dungeons.json}: one {@link Sound} per {@link SoundMoment}, each of
 * which can be disabled. Moments missing from the file use their default.
 */
public final class SoundSettings {
	/** One moment's setting. */
	public record Entry(Sound sound, boolean enabled) {
	}

	private final Map<SoundMoment, Entry> entries;

	/** @param entries per moment; missing moments get their default */
	public SoundSettings(Map<SoundMoment, Entry> entries) {
		Map<SoundMoment, Entry> all = new EnumMap<>(SoundMoment.class);
		for (SoundMoment moment : SoundMoment.values()) {
			all.put(moment, entries.getOrDefault(moment, new Entry(moment.defaultSound(), true)));
		}
		this.entries = Collections.unmodifiableMap(all);
	}

	public static SoundSettings defaults() {
		return new SoundSettings(Map.of());
	}

	public Entry entry(SoundMoment moment) {
		return entries.get(moment);
	}

	/** What to play for a cue (its pitch factor applied), or empty if that moment is disabled. */
	public Optional<Sound> play(SoundCue cue) {
		Entry entry = entries.get(cue.moment());
		return entry.enabled() ? Optional.of(entry.sound().pitchedBy(cue.pitchFactor())) : Optional.empty();
	}

	/** The ids of every enabled sound. */
	public Set<String> enabledIds() {
		Set<String> ids = new LinkedHashSet<>();
		entries.values().stream().filter(Entry::enabled).forEach(e -> ids.add(e.sound().id()));
		return ids;
	}

	/**
	 * Refuses the first enabled sound whose id isn't a real sound.
	 *
	 * @param known whether a sound id exists (the game's sound registry)
	 * @throws DungeonException naming the moment and the id
	 */
	public void checkKnown(Predicate<String> known) throws DungeonException {
		for (Map.Entry<SoundMoment, Entry> entry : entries.entrySet()) {
			String id = entry.getValue().sound().id();
			if (entry.getValue().enabled() && !known.test(id)) {
				throw new DungeonException("sounds." + entry.getKey().configKey() + ": " + id + " is not a Minecraft sound");
			}
		}
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof SoundSettings other && entries.equals(other.entries);
	}

	@Override
	public int hashCode() {
		return entries.hashCode();
	}

	@Override
	public String toString() {
		return "SoundSettings" + entries;
	}
}
