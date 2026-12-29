package dev.sounecraft;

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
		int left = (g.guiWidth() - WIDTH) / 2;

		Glass.texture(g, Glass.DYNAMIC_ISLAND_BG, left, 0, WIDTH, HEIGHT);
		Glass.texture(g, Glass.DYNAMIC_ISLAND_FRAME, left, 0, WIDTH, HEIGHT);
		Glass.texture(g, Glass.ALBUM_PLACEHOLDER, left + INSET + 5, 4, ART, ART);

		int textX = left + INSET + ART + 11;
		int textWidth = left + WIDTH - INSET - 6 - textX;
		// While synced lyrics are running, the sung line takes the place of title and artist.
		String lyric = player.lyricLine();
		if (lyric != null) {
			var lines = Glass.wrap(lyric, textWidth, true, 2);
			int y = lines.size() == 1 ? 11 : 5;
			for (String line : lines) {
				Glass.text(g, line, textX, y, Glass.TEXT, true);
				y += 12;
			}
			return;
		}
		Glass.text(g, Glass.fit(player.displayTitle(), textWidth, true), textX, 2, Glass.TEXT, true);
		Glass.text(g, Glass.fit(player.artist(), textWidth, false), textX, 13, Glass.MUTED, false);
		Glass.text(g, "Lyrics Unavailable", textX, 22, Glass.SUBTLE, false);
	}
}
