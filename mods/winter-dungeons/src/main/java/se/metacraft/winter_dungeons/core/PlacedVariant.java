package se.metacraft.winter_dungeons.core;

/** A Variant as it stands in its Slot during a Run; the markers are where they are in the world. */
public record PlacedVariant(String name, BlockBox slot, VariantMarkers markers) {
}
