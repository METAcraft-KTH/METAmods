package se.metacraft.winter_dungeons.mc.util;

import se.metacraft.winter_dungeons.core.setup.InfoLine;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Admin chat text: always the {@code default} scheme ({@link Look#DEFAULT}), whatever a Dungeon's own scheme is
 * (SPEC.md section 13). Player-facing text uses the Dungeon's {@link Look} instead.
 */
public final class Chat {
	private static final Look ADMIN = Look.DEFAULT;

	private Chat() {
	}

	/** {@code [Dungeons] } */
	public static MutableComponent prefix() {
		return ADMIN.prefix();
	}

	/** {@code [Dungeons] <text>} */
	public static MutableComponent message(String text) {
		return ADMIN.message(text);
	}

	/** {@code [Dungeons] Winter: <text>}, e.g. {@code [Dungeons] Winter: Start Point set at 120 64 -40}. */
	public static MutableComponent about(String dungeonName, String text) {
		return prefix().append(dungeonName(dungeonName)).append(ADMIN.value(": " + text));
	}

	/** {@code [Dungeons] <text>} in red, for refused commands. */
	public static MutableComponent error(String text) {
		return prefix().append(Component.literal(text).withStyle(ChatFormatting.RED));
	}

	public static MutableComponent dungeonName(String name) {
		return ADMIN.name(name);
	}

	/** {@code   Label: value} */
	public static MutableComponent infoLine(InfoLine line) {
		return ADMIN.label("  " + line.label() + ": ").append(ADMIN.value(line.value()));
	}
}
