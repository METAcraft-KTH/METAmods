package se.metacraft.endopening;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

/**
 * A boss bar title with the pack's End portal frame drawn round the bar under it. The game centres the whole title over the
 * bar, so spacing glyphs put the frame round the bar and the text back in the middle, which takes knowing how wide the text
 * is: the server measures it with vanilla's glyph widths.
 */
final class BarTitle {

	private static final FontDescription FONT = new FontDescription.Resource(Identifier.fromNamespaceAndPath(EndOpening.NAMESPACE, "bar"));
	private static final char FRAME = '';
	/** How wide the frame is, and how far it moves what comes after it: one more, as with every glyph. */
	private static final int FRAME_WIDTH = 214, FRAME_ADVANCE = FRAME_WIDTH + 1;
	/** The spacing glyphs move by minus and plus each power of two up to this. */
	private static final int SPACE_BITS = 9;

	private BarTitle() {
	}

	static Component of(String text) {
		int width = width(text);
		int before = -FRAME_ADVANCE + FRAME_WIDTH / 2 - width / 2;
		int after = FRAME_WIDTH - FRAME_ADVANCE - before - width;
		// Siblings of an empty root, since a component's style carries over to what is appended to it.
		return Component.empty()
				.append(Component.literal(FRAME + space(before)).withStyle(style -> style.withFont(FONT).withShadowColor(0)))
				.append(Component.literal(text))
				.append(Component.literal(space(after)).withStyle(style -> style.withFont(FONT)));
	}

	private static String space(int amount) {
		var out = new StringBuilder();
		int base = amount < 0 ? 0xF800 : 0xF820;
		int left = Math.abs(amount);
		for (int bit = 0; bit < SPACE_BITS && left > 0; bit++, left >>= 1) {
			if ((left & 1) != 0) out.append((char) (base + bit));
		}
		return out.toString();
	}

	/** How wide vanilla draws the text: 6 for most characters, less for the narrow ones. */
	private static int width(String text) {
		int width = 0;
		for (char c : text.toCharArray()) {
			width += switch (c) {
				case ' ' -> 4;
				case '!', '\'', ',', '.', ':', ';', 'i', '|' -> 2;
				case '`', 'l' -> 3;
				case '"', '(', ')', '*', 'I', '[', ']', 't', '{', '}' -> 4;
				case '<', '>', 'f', 'k' -> 5;
				case '@', '~' -> 7;
				default -> 6;
			};
		}
		return width;
	}
}
