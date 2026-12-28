package dev.sounecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** The always-visible pill at the top of the HUD. */
public final class DynamicIsland {
	private static final int WIDTH = 140;
	private static final int HEIGHT = 26;
	private static final int TOP = 4;
	private static final int BACKGROUND = 0xE0000000;

	private DynamicIsland() {
	}

	public static void render(GuiGraphics graphics, LocalPlayer player) {
		Font font = Minecraft.getInstance().font;
		int center = graphics.guiWidth() / 2;
		int left = center - WIDTH / 2;
		int right = left + WIDTH;
		int bottom = TOP + HEIGHT;

		// Three overlapping rectangles give slightly rounded corners.
		graphics.fill(left + 3, TOP, right - 3, bottom, BACKGROUND);
		graphics.fill(left, TOP + 3, left + 3, bottom - 3, BACKGROUND);
		graphics.fill(right - 3, TOP + 3, right, bottom - 3, BACKGROUND);
		graphics.fill(left + 1, TOP + 1, left + 3, TOP + 3, BACKGROUND);
		graphics.fill(left + 1, bottom - 3, left + 3, bottom - 1, BACKGROUND);
		graphics.fill(right - 3, TOP + 1, right - 1, TOP + 3, BACKGROUND);
		graphics.fill(right - 3, bottom - 3, right - 1, bottom - 1, BACKGROUND);

		String status = (player.isPlaying() ? "\u25B6 " : "") + player.title();
		if (font.width(status) > WIDTH - 10) {
			status = font.plainSubstrByWidth(status, WIDTH - 10 - font.width("...")) + "...";
		}

		// Lyrics are not implemented yet.
		graphics.drawCenteredString(font, status, center, TOP + 4, 0xFFFFFFFF);
		graphics.drawCenteredString(font, "Lyrics Unavailable", center, TOP + 15, 0xFFAAAAAA);
	}
}
