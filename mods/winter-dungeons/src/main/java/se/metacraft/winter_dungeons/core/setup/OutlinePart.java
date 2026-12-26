package se.metacraft.winter_dungeons.core.setup;

/** A Dungeon part drawn by {@code /dungeon <name> show}, with its particle colour (SPEC.md section 8). */
public enum OutlinePart {
	QUEUE_ZONE(0x55FF55),
	TRIGGER(0xFFFF55),
	SPAWN_POINT(0xFF5555),
	BOSS(0xAA00FF),
	START(0x5555FF),
	EXIT(0xFFFFFF),
	GATE(0xFFAA00),
	CHECKPOINT(0x55FFFF),
	SLOT(0xFF55FF),
	VARIANT(0x00AAAA),
	MARKER(0xAAAAAA),
	BRIDGE(0x00AA00),
	MAZE(0xAA5500),
	/** What the selector tool has selected. */
	SELECTION(0xFF77AA);

	private final int rgb;

	OutlinePart(int rgb) {
		this.rgb = rgb;
	}

	/** The colour as {@code 0xRRGGBB}. */
	public int rgb() {
		return rgb;
	}
}
