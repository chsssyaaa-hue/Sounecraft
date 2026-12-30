package dev.sounecraft;

import net.minecraft.client.gui.GuiGraphics;

import java.nio.file.Path;
import java.util.Locale;

/** Always visible, attached to the top screen edge: artwork, title, artist and lyrics state. */
public final class DynamicIsland {
	// The 360x44 texture at 0.8 scale, so its curved top transitions are not distorted.
	private static final int WIDTH = 288;
	private static final int HEIGHT = 35;
	/** The solid body starts this far inside the texture; outside it are the curves. */
	private static final int INSET = 16;
	private static final int ART = 24;
	private static final int BARS_WIDTH = 11;

	private static Path lastTrack;
	private static int lastIndex = -1;
	private static long lastFrame;
	private static float scrollX, boxX, boxWidth;

	private DynamicIsland() {
	}

	public static void render(GuiGraphics g, LocalPlayer player) {
		int left = (g.guiWidth() - WIDTH) / 2;

		Glass.texture(g, Glass.DYNAMIC_ISLAND_BG, left, 0, WIDTH, HEIGHT);
		Glass.texture(g, Glass.DYNAMIC_ISLAND_FRAME, left, 0, WIDTH, HEIGHT);
		Glass.texture(g, CoverArt.texture(), left + INSET + 5, 4, ART, ART);

		int textX = left + INSET + ART + 11;
		int textWidth = left + WIDTH - INSET - 6 - textX;
		// While synced lyrics are running, the sung line takes the place of title and artist.
		LocalPlayer.Sung sung = Settings.on(Settings.Key.ISLAND_LYRICS) ? player.sung() : null;
		if (sung != null) {
			boolean bars = Settings.on(Settings.Key.EQUALIZER);
			renderLyric(g, sung, textX, bars ? textWidth - BARS_WIDTH - 4 : textWidth);
			if (bars) {
				renderBars(g, textX + textWidth - BARS_WIDTH, player.isPlaying());
			}
			return;
		}
		Glass.text(g, Glass.fit(player.displayTitle(), textWidth, true), textX, 2, Glass.TEXT, true);
		Glass.text(g, Glass.fit(player.artist(), textWidth, false), textX, 13, Glass.MUTED, false);
		// With island lyrics switched off, only say "Unavailable" when that is true.
		if (Settings.on(Settings.Key.ISLAND_LYRICS) || player.lyricLine() == null) {
			Glass.text(g, "Lyrics Unavailable", textX, 22, Glass.SUBTLE, false);
		}
	}

	/** One line in capitals: a box glides to the sung word and long lines scroll with it. */
	private static void renderLyric(GuiGraphics g, LocalPlayer.Sung sung, int x, int width) {
		String[] words = sung.text().toUpperCase(Locale.ROOT).split("\\s+");
		int current = LyricsText.wordAt(words, sung.age(), sung.duration());
		int space = Glass.width("A A", true) - Glass.width("AA", true);
		int[] starts = new int[words.length];
		int[] widths = new int[words.length];
		int total = 0;
		for (int i = 0; i < words.length; i++) {
			starts[i] = total;
			widths[i] = Glass.width(words[i], true);
			total += widths[i] + (i + 1 < words.length ? space : 0);
		}
		float scroll = Math.max(0, Math.min(total - width + 4, starts[current] + widths[current] / 2f - width / 2f));

		boolean newLine = sung.index() != lastIndex || !sung.track().equals(lastTrack);
		long now = System.nanoTime();
		// Frame-rate independent easing toward the target.
		boolean animate = Settings.on(Settings.Key.ANIMATION);
		float ease = newLine || !animate ? 1 : 1 - (float) Math.exp(-(now - lastFrame) / 1e9 * 16);
		lastFrame = now;
		lastIndex = sung.index();
		lastTrack = sung.track();
		scrollX += (scroll - scrollX) * ease;
		boxX += (starts[current] - boxX) * ease;
		boxWidth += (widths[current] - boxWidth) * ease;

		float enter = animate ? Math.max(0, Math.min(1, sung.age() / 0.25f)) : 1;
		int y = 13 + Math.round((1 - enter) * 8);
		int alpha = Math.max(8, Math.round(enter * 255)) << 24;

		g.enableScissor(x - 3, 2, x + width + 3, HEIGHT - 3);
		g.pose().pushMatrix();
		g.pose().translate(x + 2 - scrollX, 0);
		boolean byWord = Settings.get(Settings.Key.HIGHLIGHT).equals("Word");
		if (byWord) {
			Glass.shape(g, Glass.WORD, Math.round(boxX) - 3, y - 3, Math.round(boxWidth) + 6, 15,
					Glass.named(Settings.get(Settings.Key.ISLAND_COLOR)));
		}
		for (int i = 0; i < words.length; i++) {
			int color = !byWord || i < current ? 0xFFFFFF : i == current ? 0x08111F : 0x8C97AB;
			Glass.text(g, words[i], starts[i], y, alpha | color, true);
		}
		g.pose().popMatrix();
		g.disableScissor();
	}

	private static void renderBars(GuiGraphics g, int x, boolean playing) {
		double time = System.nanoTime() / 1e9;
		for (int i = 0; i < 4; i++) {
			int height = playing ? 3 + (int) Math.round(4 * (1 + Math.sin(time * (7 + i * 1.7) + i * 2))) : 3;
			int top = 17 - height / 2;
			g.fill(x + i * 3, top, x + i * 3 + 2, top + height, Glass.named(Settings.get(Settings.Key.ISLAND_COLOR)));
		}
	}
}
