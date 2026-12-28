package dev.sounecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Always visible, attached to the top screen edge: artwork, title, artist and lyrics state. */
public final class DynamicIsland {
	// The 360x44 texture at 0.8 scale, so its curved top transitions are not distorted.
	private static final int WIDTH = 288;
	private static final int HEIGHT = 35;
	/** The solid body starts this far inside the texture; outside it are the curves. */
	private static final int INSET = 16;
	private static final int ART = 24;

	private DynamicIsland() {
	}

	public static void render(GuiGraphics g, LocalPlayer player) {
		Font font = Minecraft.getInstance().font;
		int left = (g.guiWidth() - WIDTH) / 2;

		Glass.texture(g, Glass.DYNAMIC_ISLAND_BG, left, 0, WIDTH, HEIGHT);
		Glass.texture(g, Glass.DYNAMIC_ISLAND_FRAME, left, 0, WIDTH, HEIGHT);
		Glass.texture(g, Glass.ALBUM_PLACEHOLDER, left + INSET + 5, 4, ART, ART);

		int textX = left + INSET + ART + 11;
		int textWidth = left + WIDTH - INSET - 6 - textX;
		g.drawString(font, GlassButton.fit(font, player.displayTitle(), textWidth), textX, 3, Glass.TEXT, false);
		g.drawString(font, GlassButton.fit(font, player.artist(), textWidth), textX, 13, Glass.MUTED, false);
		// Lyrics are not implemented yet.
		g.drawString(font, "Lyrics Unavailable", textX, 23, Glass.SUBTLE, false);
	}
}
