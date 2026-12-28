package dev.sounecraft;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Shared frosted-glass look: translucent rounded panels with crisp 1px rims. */
final class Glass {
	static final Identifier MAIN_PANEL_BG = tex("panels/main_panel_bg.png");
	static final Identifier MAIN_PANEL_FRAME = tex("panels/main_panel_frame.png");
	static final Identifier SIDEBAR_BG = tex("panels/sidebar_bg.png");
	static final Identifier SIDEBAR_FRAME = tex("panels/sidebar_frame.png");
	static final Identifier DYNAMIC_ISLAND_BG = tex("panels/dynamic_island_bg.png");
	static final Identifier DYNAMIC_ISLAND_FRAME = tex("panels/dynamic_island_frame.png");

	static final Identifier BTN_NORMAL = tex("buttons/btn_normal.png");
	static final Identifier BTN_HOVER = tex("buttons/btn_hover.png");
	static final Identifier BTN_PRESSED = tex("buttons/btn_pressed.png");
	static final Identifier BTN_DISABLED = tex("buttons/btn_disabled.png");
	static final Identifier BTN_ICON_NORMAL = tex("buttons/btn_icon_normal.png");
	static final Identifier BTN_ICON_HOVER = tex("buttons/btn_icon_hover.png");
	static final Identifier BTN_ICON_PRESSED = tex("buttons/btn_icon_pressed.png");
	static final Identifier BTN_ICON_DISABLED = tex("buttons/btn_icon_disabled.png");

	static final Identifier ALBUM_PLACEHOLDER = tex("placeholders/album_artwork_placeholder.png");
	static final Identifier ICON_PLAY = tex("icons/playback/playback_play.png");
	static final Identifier ICON_PAUSE = tex("icons/playback/playback_pause.png");
	static final Identifier ICON_CLOSE = tex("icons/ui/ui_close.png");
	static final Identifier ICON_SOURCE_OFFLINE = tex("icons/sources/source_offline_music.png");
	static final Identifier ICON_SOURCE_SPOTIFY = tex("icons/sources/source_spotify.png");
	static final Identifier ICON_SOURCE_YT_MUSIC = tex("icons/sources/source_youtube_music.png");

	static final Identifier LYRICS_PLACEHOLDER = tex("placeholders/lyrics_unavailable_placeholder.png");

	static final int PANEL = 0x8C121722;
	static final int PANEL_BORDER = 0x38FFFFFF;
	static final int PILL_BG = 0x5A121722;
	static final int PILL_ACTIVE = 0x45FFFFFF;
	static final int PILL_ACTIVE_BORDER = 0x70FFFFFF;
	static final int ROW = 0x16FFFFFF;
	static final int ROW_HOVER = 0x32FFFFFF;
	static final int ROW_BORDER = 0x18FFFFFF;
	static final int ROW_HOVER_BORDER = 0x38FFFFFF;
	static final int SELECTED = 0x4539B093;
	static final int SELECTED_BORDER = 0x906AE6C8;
	static final int ACCENT = 0xFF6AE6C8;
	static final int PRIMARY = 0xF2FFFFFF;
	static final int PRIMARY_HOVER = 0xFFFFFFFF;
	static final int PRIMARY_TEXT = 0xFF141820;
	static final int TEXT = 0xFFFFFFFF;
	static final int MUTED = 0xFFB8C2D4;
	static final int SUBTLE = 0xFF8C97AB;
	static final int DIVIDER = 0x22FFFFFF;

	private Glass() {
	}

	static Identifier navIcon(String name) {
		return tex("icons/nav/nav_" + name + ".png");
	}

	private static Identifier tex(String path) {
		return Identifier.fromNamespaceAndPath("sounecraft", "textures/gui/" + path);
	}

	/** Draws a full RGBA GUI texture scaled cleanly into the target rectangle. */
	static void texture(GuiGraphics g, Identifier id, int x, int y, int w, int h) {
		g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0.0f, 0.0f, w, h, w, h, w, h);
	}

	static void rounded(GuiGraphics g, int x, int y, int w, int h, int color) {
		if (w <= 0 || h <= 0) {
			return;
		}
		if (w < 8 || h < 8) {
			g.fill(x, y, x + w, y + h, color);
			return;
		}
		int[] inset = {4, 2, 1, 1};
		for (int i = 0; i < inset.length; i++) {
			g.fill(x + inset[i], y + i, x + w - inset[i], y + i + 1, color);
			g.fill(x + inset[i], y + h - i - 1, x + w - inset[i], y + h - i, color);
		}
		g.fill(x, y + inset.length, x + w, y + h - inset.length, color);
	}

	/** Draws a rounded panel with a non-overlapping 1px translucent rim so alpha never double-blends. */
	static void card(GuiGraphics g, int x, int y, int w, int h, int fill, int border) {
		if (w < 10 || h < 10) {
			rounded(g, x, y, w, h, fill);
			return;
		}
		// Outer rim rows (top & bottom).
		g.fill(x + 4, y, x + w - 4, y + 1, border);
		g.fill(x + 4, y + h - 1, x + w - 4, y + h, border);

		// Corner steps + interior fill without overlap.
		g.fill(x + 2, y + 1, x + 4, y + 2, border);
		g.fill(x + 4, y + 1, x + w - 4, y + 2, fill);
		g.fill(x + w - 4, y + 1, x + w - 2, y + 2, border);

		g.fill(x + 2, y + h - 2, x + 4, y + h - 1, border);
		g.fill(x + 4, y + h - 2, x + w - 4, y + h - 1, fill);
		g.fill(x + w - 4, y + h - 2, x + w - 2, y + h - 1, border);

		g.fill(x + 1, y + 2, x + 2, y + 4, border);
		g.fill(x + 2, y + 2, x + w - 2, y + 4, fill);
		g.fill(x + w - 2, y + 2, x + w - 1, y + 4, border);

		g.fill(x + 1, y + h - 4, x + 2, y + h - 2, border);
		g.fill(x + 2, y + h - 4, x + w - 2, y + h - 2, fill);
		g.fill(x + w - 2, y + h - 4, x + w - 1, y + h - 2, border);

		// Straight left/right rims and center body.
		g.fill(x, y + 4, x + 1, y + h - 4, border);
		g.fill(x + 1, y + 4, x + w - 1, y + h - 4, fill);
		g.fill(x + w - 1, y + 4, x + w, y + h - 4, border);
	}

	/** Compact pill/button shape with a crisp 1px rim (radius 3). */
	static void pill(GuiGraphics g, int x, int y, int w, int h, int fill, int border) {
		if (w < 8 || h < 8) {
			g.fill(x, y, x + w, y + h, fill);
			return;
		}
		g.fill(x + 2, y, x + w - 2, y + 1, border);
		g.fill(x + 2, y + h - 1, x + w - 2, y + h, border);

		g.fill(x + 1, y + 1, x + 2, y + 2, border);
		g.fill(x + 2, y + 1, x + w - 2, y + 2, fill);
		g.fill(x + w - 2, y + 1, x + w - 1, y + 2, border);

		g.fill(x + 1, y + h - 2, x + 2, y + h - 1, border);
		g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, fill);
		g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, border);

		g.fill(x, y + 2, x + 1, y + h - 2, border);
		g.fill(x + 1, y + 2, x + w - 1, y + h - 2, fill);
		g.fill(x + w - 1, y + 2, x + w, y + h - 2, border);
	}
}
