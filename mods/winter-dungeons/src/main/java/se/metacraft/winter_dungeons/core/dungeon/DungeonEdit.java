package se.metacraft.winter_dungeons.core.dungeon;

/** Makes a changed copy of an immutable part of a Dungeon's setup, or refuses to. */
@FunctionalInterface
public interface DungeonEdit<T> {
	T apply(T before) throws DungeonException;
}
