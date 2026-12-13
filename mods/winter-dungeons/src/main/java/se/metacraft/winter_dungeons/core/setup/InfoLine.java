package se.metacraft.winter_dungeons.core.setup;

/** One {@code label: value} line of {@code /dungeon <name> info}. The Minecraft layer colours label and value. */
public record InfoLine(String label, String value) {
}
