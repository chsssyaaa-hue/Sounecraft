package dev.sounecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/** Bright glass look from the Stitch design: textures, colors and the UI font. */
final class Glass {
	static final int NAVY = 0xFF0B2545;
	static final int SLATE = 0xFF2B4C6F;
	static final int ACCENT = 0xFF0284C7;
	static final int TRACK = 0x66FFFFFF;
	static final int ACCENT_BRIGHT = 0xFF38BDF8;
	// Used on the black Dynamic Island only.
	static final int TEXT = 0xFFFFFFFF;
	static final int MUTED = 0xFFB8C2D4;
	static final int SUBTLE = 0xFF8C97AB;

	static final Identifier DYNAMIC_ISLAND_BG = tex("panels/dynamic_island_bg.png");
	static final Identifier DYNAMIC_ISLAND_FRAME = tex("panels/dynamic_island_frame.png");
	static final Identifier ALBUM_PLACEHOLDER = tex("placeholders/album_artwork_placeholder.png");
	static final Identifier ICON_CLOSE = tex("icons/ui/ui_close.png");
	static final Identifier ICON_PLAY = tex("light/play.png");
	static final Identifier ICON_PAUSE = tex("light/pause.png");
	static final Identifier ICON_NEXT = tex("light/next.png");
	static final Identifier ICON_PREVIOUS = tex("light/previous.png");

	/** A rounded texture and its corner radius in GUI pixels. */
	record Shape(Identifier texture, int radius) {
	}

	static final Identifier SWITCH_ON = tex("light/switch_on.png");
	static final Identifier SWITCH_OFF = tex("light/switch_off.png");
	static final Identifier SWITCH_KNOB = tex("light/switch_knob.png");

	/** The color picked by name in the settings. */
	static int named(String name) {
		return switch (name) {
			case "Blue" -> 0xFF38BDF8;
			case "Purple" -> 0xFFA78BFA;
			case "Pink" -> 0xFFF472B6;
			case "Green" -> 0xFF34D399;
			case "Yellow" -> 0xFFFDE047;
			default -> 0xFFFFFFFF;
		};
	}

	static void tinted(GuiGraphics g, Identifier id, int x, int y, int w, int h, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0.0f, 0.0f, w, h, w, h, w, h, color);
	}

	static final Shape WORD = new Shape(tex("light/word.png"), 5);
	static final Shape WINDOW = new Shape(tex("light/window.png"), 18);
	static final Shape PANEL = new Shape(tex("light/panel.png"), 12);
	static final Shape ROW = new Shape(tex("light/row.png"), 10);
	static final Shape ROW_HOVER = new Shape(tex("light/row_hover.png"), 10);
	static final Shape ROW_ACTIVE = new Shape(tex("light/row_active.png"), 10);

	private static final Style UI = Style.EMPTY.withFont(new FontDescription.Resource(id("ui")));
	private static final Style BOLD = Style.EMPTY.withFont(new FontDescription.Resource(id("bold")));
	/** The same face drawn at a higher resolution, for text that is scaled up. */
	private static final Style DISPLAY = Style.EMPTY.withFont(new FontDescription.Resource(id("display")));

	private Glass() {
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("sounecraft", path);
	}

	private static Identifier tex(String path) {
		return id("textures/gui/" + path);
	}

	static Identifier navIcon(String name) {
		return tex("icons/nav/nav_" + name + ".png");
	}

	static void texture(GuiGraphics g, Identifier id, int x, int y, int w, int h) {
		g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0.0f, 0.0f, w, h, w, h, w, h);
	}

	/** A white icon tinted to the given color. */
	static void icon(GuiGraphics g, Identifier id, int x, int y, int size, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0.0f, 0.0f, size, size, size, size, size, size, color);
	}

	/** Draws a rounded shape at any size: corners keep their shape, only the middle stretches. */
	static void shape(GuiGraphics g, Shape shape, int x, int y, int w, int h) {
		shape(g, shape, x, y, w, h, 0xFFFFFFFF);
	}

	static void shape(GuiGraphics g, Shape shape, int x, int y, int w, int h, int color) {
		int r = Math.min(shape.radius(), Math.min(w, h) / 2);
		int corner = shape.radius() * 3;
		int size = corner * 2 + 4;
		int[] xs = {x, x + r, x + w - r, x + w};
		int[] ys = {y, y + r, y + h - r, y + h};
		int[] uv = {0, corner, size - corner, size};
		for (int col = 0; col < 3; col++) {
			for (int row = 0; row < 3; row++) {
				int width = xs[col + 1] - xs[col];
				int height = ys[row + 1] - ys[row];
				if (width > 0 && height > 0) {
					g.blit(RenderPipelines.GUI_TEXTURED, shape.texture(), xs[col], ys[row], uv[col], uv[row],
							width, height, uv[col + 1] - uv[col], uv[row + 1] - uv[row], size, size, color);
				}
			}
		}
	}

	private static Component styled(String text, boolean bold) {
		return Component.literal(text).withStyle(bold ? BOLD : UI);
	}

	static int width(String text, boolean bold) {
		return Minecraft.getInstance().font.width(styled(text, bold));
	}

	/** Shortens text with "..." until it fits. */
	static String fit(String text, int maxWidth, boolean bold) {
		if (width(text, bold) <= maxWidth) {
			return text;
		}
		int end = text.length();
		while (end > 0 && width(text.substring(0, end) + "...", bold) > maxWidth) {
			end = text.offsetByCodePoints(end, -1);
		}
		return end == 0 ? "" : text.substring(0, end) + "...";
	}

	static int displayWidth(String text) {
		return Minecraft.getInstance().font.width(Component.literal(text).withStyle(DISPLAY));
	}

	static void display(GuiGraphics g, String text, int color) {
		g.drawString(Minecraft.getInstance().font, Component.literal(text).withStyle(DISPLAY), 0, 0, color, false);
	}

	/** The colour for highlights: the cover's when there is one, else the chosen one. */
	static int accent() {
		int cover = CoverArt.accent();
		return cover != 0 ? cover : named(Settings.get(Settings.Key.ISLAND_COLOR));
	}

	static void text(GuiGraphics g, String text, int x, int y, int color, boolean bold) {
		Font font = Minecraft.getInstance().font;
		g.drawString(font, styled(text, bold), x, y, color, false);
	}

	/** Splits text into at most maxLines lines; the last one is shortened if needed. */
	static java.util.List<String> wrap(String text, int maxWidth, boolean bold, int maxLines) {
		java.util.List<String> lines = new java.util.ArrayList<>();
		String line = "";
		for (String word : text.split(" ")) {
			String longer = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && width(longer, bold) > maxWidth && lines.size() < maxLines - 1) {
				lines.add(line);
				line = word;
			} else {
				line = longer;
			}
		}
		lines.add(fit(line, maxWidth, bold));
		return lines;
	}

	static void centered(GuiGraphics g, String text, int centerX, int y, int maxWidth, int color, boolean bold) {
		String fitted = fit(text, maxWidth, bold);
		text(g, fitted, centerX - width(fitted, bold) / 2, y, color, bold);
	}
}
