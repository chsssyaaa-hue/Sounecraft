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

		Glass.texture(graphics, Glass.DYNAMIC_ISLAND_BG, left, TOP, WIDTH, HEIGHT);
		Glass.texture(graphics, Glass.DYNAMIC_ISLAND_FRAME, left, TOP, WIDTH, HEIGHT);

		String status = (player.isPlaying() ? "\u25B6 " : "") + player.title();
		if (font.width(status) > WIDTH - 14) {
			status = font.plainSubstrByWidth(status, WIDTH - 14 - font.width("...")) + "...";
		}

		// Lyrics are not implemented yet.
		graphics.drawCenteredString(font, status, center, TOP + 4, 0xFFFFFFFF);
		graphics.drawCenteredString(font, "Lyrics Unavailable", center, TOP + 15, 0xFFAAAAAA);
	}
}
