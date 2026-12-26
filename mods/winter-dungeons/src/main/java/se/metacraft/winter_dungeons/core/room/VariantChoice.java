package se.metacraft.winter_dungeons.core.room;

import se.metacraft.winter_dungeons.core.geometry.BlockBox;

/** Exactly what a Slot has to be prepared with: equal while neither the Slot nor the saved Variant changes. */
public record VariantChoice(String variant, BlockBox slot, long savedAt) {
}
