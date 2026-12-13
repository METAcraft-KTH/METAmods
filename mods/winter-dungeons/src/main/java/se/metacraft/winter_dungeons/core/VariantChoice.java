package se.metacraft.winter_dungeons.core;

/** Exactly what a Slot has to be prepared with: equal while neither the Slot nor the saved Variant changes. */
public record VariantChoice(String variant, BlockBox slot, long savedAt) {
}
