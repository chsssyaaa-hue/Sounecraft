package dev.sounecraft;

import net.minecraft.client.gui.GuiGraphics;

/** Shared look: translucent rounded panels. */
final class Glass {
	static final int PANEL = 0xA0101420;
	static final int ROW = 0x30FFFFFF;
	static final int ROW_HOVER = 0x50FFFFFF;
	static final int SELECTED = 0xC02F8F7A;
	static final int TEXT = 0xFFFFFFFF;
	static final int MUTED = 0xFFB4BCCB;

	private Glass() {
	}

	static void rounded(GuiGraphics g, int x, int y, int w, int h, int color) {
		int[] inset = {4, 2, 1, 1};
		for (int i = 0; i < inset.length; i++) {
			g.fill(x + inset[i], y + i, x + w - inset[i], y + i + 1, color);
			g.fill(x + inset[i], y + h - i - 1, x + w - inset[i], y + h - i, color);
		}
		g.fill(x, y + inset.length, x + w, y + h - inset.length, color);
	}
}
