package dev.sounecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

final class GlassButton extends AbstractWidget {
	enum Style {
		TAB,
		SUBTLE,
		ICON,
		PRIMARY,
		TRACK,
		NAV
	}

	private final Style style;
	private final Supplier<String> label;
	private final Supplier<String> badge;
	private final Supplier<Identifier> icon;
	private final BooleanSupplier selected;
	private final BooleanSupplier playing;
	private final Runnable action;

	GlassButton(int x, int y, int w, int h, Supplier<String> label, BooleanSupplier selected, Runnable action) {
		this(x, y, w, h, Style.TAB, label, () -> "", () -> null, selected, () -> false, action);
	}

	GlassButton(int x, int y, int w, int h, Supplier<String> label, Supplier<Identifier> icon,
			BooleanSupplier selected, Runnable action) {
		this(x, y, w, h, Style.TAB, label, () -> "", icon, selected, () -> false, action);
	}

	private GlassButton(int x, int y, int w, int h, Style style, Supplier<String> label, Supplier<String> badge,
			Supplier<Identifier> icon, BooleanSupplier selected, BooleanSupplier playing, Runnable action) {
		super(x, y, w, h, Component.literal(label.get()));
		this.style = style;
		this.label = label;
		this.badge = badge;
		this.icon = icon;
		this.selected = selected;
		this.playing = playing;
		this.action = action;
	}

	static GlassButton subtle(int x, int y, int w, int h, Supplier<String> label, Runnable action) {
		return new GlassButton(x, y, w, h, Style.SUBTLE, label, () -> "", () -> null, () -> false, () -> false, action);
	}

	static GlassButton icon(int x, int y, int w, int h, String narration, Supplier<Identifier> icon, Runnable action) {
		return new GlassButton(x, y, w, h, Style.ICON, () -> narration, () -> "", icon, () -> false, () -> false, action);
	}

	static GlassButton primary(int x, int y, int w, int h, Supplier<String> label, Supplier<Identifier> icon,
			Runnable action) {
		return new GlassButton(x, y, w, h, Style.PRIMARY, label, () -> "", icon, () -> false, () -> false, action);
	}

	static GlassButton nav(int x, int y, int w, int h, String label, Identifier icon, BooleanSupplier selected,
			Runnable action) {
		return new GlassButton(x, y, w, h, Style.NAV, () -> label, () -> "", () -> icon, selected, () -> false, action);
	}

	static GlassButton track(int x, int y, int w, int h, Supplier<String> label, Supplier<String> badge,
			BooleanSupplier selected, BooleanSupplier playing, Runnable action) {
		return new GlassButton(x, y, w, h, Style.TRACK, label, badge, () -> null, selected, playing, action);
	}

	@Override
	protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
		Font font = Minecraft.getInstance().font;
		boolean isSelected = selected.getAsBoolean();
		boolean hovered = isHoveredOrFocused();
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();
		int textY = y + (h - 8) / 2;

		switch (style) {
			case NAV -> {
				if (isSelected || hovered) {
					Glass.texture(g, isSelected ? Glass.BTN_PRESSED : Glass.BTN_HOVER, x, y, w, h);
				}
				int size = Math.min(10, h - 2);
				Glass.texture(g, icon.get(), x + 4, y + (h - size) / 2, size, size);
				int color = isSelected || hovered ? Glass.TEXT : Glass.MUTED;
				int room = w - size - 10;
				String text = label.get();
				// Long names shrink a little on small screens instead of being cut off.
				float scale = Math.max(0.75f, Math.min(1f, (float) room / font.width(text)));
				g.pose().pushMatrix();
				g.pose().translate(x + size + 7, y + (h - 8 * scale) / 2);
				g.pose().scale(scale, scale);
				g.drawString(font, fit(font, text, (int) (room / scale)), 0, 0, color, false);
				g.pose().popMatrix();
			}
			case TAB -> {
				Identifier bg = !active ? Glass.BTN_DISABLED
						: isSelected ? Glass.BTN_PRESSED
						: hovered ? Glass.BTN_HOVER
						: Glass.BTN_NORMAL;
				Glass.texture(g, bg, x, y, w, h);
				Identifier tex = icon.get();
				String text = label.get();
				if (tex != null) {
					int iconSize = Math.min(10, h - 4);
					int textW = font.width(text);
					int totalW = iconSize + 3 + textW;
					int startX = x + Math.max(3, (w - totalW) / 2);
					Glass.texture(g, tex, startX, y + (h - iconSize) / 2, iconSize, iconSize);
					int color = isSelected || hovered ? Glass.TEXT : Glass.MUTED;
					g.drawString(font, fit(font, text, w - (startX - x) - iconSize - 5), startX + iconSize + 3, textY, color, false);
				} else {
					int color = isSelected || hovered ? Glass.TEXT : Glass.MUTED;
					g.drawCenteredString(font, fit(font, text, w - 10), x + w / 2, textY, color);
				}
			}
			case SUBTLE -> {
				Identifier bg = !active ? Glass.BTN_DISABLED : hovered ? Glass.BTN_HOVER : Glass.BTN_NORMAL;
				Glass.texture(g, bg, x, y, w, h);
				g.drawCenteredString(font, fit(font, label.get(), w - 6), x + w / 2, textY, Glass.TEXT);
			}
			case ICON -> {
				Identifier bg = !active ? Glass.BTN_ICON_DISABLED : hovered ? Glass.BTN_ICON_HOVER : Glass.BTN_ICON_NORMAL;
				Glass.texture(g, bg, x, y, w, h);
				Identifier tex = icon.get();
				if (tex != null) {
					int iconSize = Math.max(8, Math.min(w, h) - 8);
					Glass.texture(g, tex, x + (w - iconSize) / 2, y + (h - iconSize) / 2, iconSize, iconSize);
				}
			}
			case PRIMARY -> {
				Identifier bg = !active ? Glass.BTN_DISABLED : hovered ? Glass.BTN_HOVER : Glass.BTN_PRESSED;
				Glass.texture(g, bg, x, y, w, h);
				Identifier tex = icon.get();
				String text = label.get();
				if (tex != null) {
					int iconSize = 11;
					int totalW = iconSize + 4 + font.width(text);
					int startX = x + Math.max(6, (w - totalW) / 2);
					Glass.texture(g, tex, startX, y + (h - iconSize) / 2, iconSize, iconSize);
					g.drawString(font, fit(font, text, w - iconSize - 14), startX + iconSize + 4, textY, Glass.TEXT, false);
				} else {
					g.drawCenteredString(font, fit(font, text, w - 12), x + w / 2, textY, Glass.TEXT);
				}
			}
			case TRACK -> {
				Identifier bg = !active ? Glass.BTN_DISABLED
						: isSelected ? Glass.BTN_PRESSED
						: hovered ? Glass.BTN_HOVER
						: Glass.BTN_NORMAL;
				Glass.texture(g, bg, x, y, w, h);

				if (isSelected) {
					g.fill(x + 2, y + 4, x + 4, y + h - 4, Glass.ACCENT);
				}

				String tag = badge.get();
				int tagWidth = tag.isEmpty() ? 0 : font.width(tag);
				int textX = x + (isSelected ? 10 : 9);
				if (isSelected) {
					Identifier stateIcon = playing.getAsBoolean() ? Glass.ICON_PLAY : Glass.ICON_PAUSE;
					Glass.texture(g, stateIcon, textX, y + (h - 10) / 2, 10, 10);
					textX += 14;
				}
				int maxTitleWidth = Math.max(12, x + w - textX - tagWidth - (tag.isEmpty() ? 8 : 14));
				g.drawString(font, fit(font, label.get(), maxTitleWidth), textX, textY,
						isSelected ? Glass.TEXT : Glass.MUTED, false);

				if (!tag.isEmpty()) {
					g.drawString(font, tag, x + w - tagWidth - 8, textY,
							isSelected ? Glass.ACCENT : Glass.SUBTLE, false);
				}
			}
		}
	}

	static String fit(Font font, String text, int maxWidth) {
		if (maxWidth <= 0) {
			return "";
		}
		if (font.width(text) <= maxWidth) {
			return text;
		}
		String ellipsis = "...";
		return font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width(ellipsis))) + ellipsis;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubled) {
		action.run();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
