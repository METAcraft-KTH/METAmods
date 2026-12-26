package se.metacraft.winter_dungeons.core.item;

import se.metacraft.winter_dungeons.core.util.Clock;

/** The right-click powers of the custom tools (SPEC.md section 23). Each player has one of each, however many tools they own. */
public enum ToolAbility {
	PICKAXE("santas_elf_pickaxe", "Deepslate power", 60, 5 * 60),
	AXE("santas_elf_axe", "Timber power", 60, 5 * 60),
	SCYTHE("elf_scythe", "Shadow power", 10, 2 * 60);

	private final String item;
	private final String title;
	private final int activeTicks;
	private final int cooldownTicks;

	ToolAbility(String item, String title, int activeSeconds, int cooldownSeconds) {
		this.item = item;
		this.title = title;
		this.activeTicks = Clock.ticks(activeSeconds);
		this.cooldownTicks = Clock.ticks(cooldownSeconds);
	}

	/** The path of the item's id; also what the use is saved under. */
	public String item() {
		return item;
	}

	public String title() {
		return title;
	}

	public int activeTicks() {
		return activeTicks;
	}

	/** Started now; the cooldown begins when the power ends. */
	public Use start(long now) {
		return new Use(now + activeTicks, now + activeTicks + cooldownTicks);
	}

	/** One use of a power, in game time. */
	public record Use(long activeUntil, long readyAt) {
		public static final Use NONE = new Use(0, 0);

		public boolean isActive(long now) {
			return now < activeUntil;
		}

		public boolean isReady(long now) {
			return now >= readyAt;
		}

		public boolean isCoolingDown(long now) {
			return !isActive(now) && !isReady(now);
		}
	}
}
