package dev.sounecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

final class GlassButton extends AbstractWidget {
	enum Style {
		TAB,
		SUBTLE,
		PRIMARY,
		TRACK
	}

	private final Style style;
	private final Supplier<String> label;
	private final Supplier<String> badge;
	private final BooleanSupplier selected;
	private final BooleanSupplier playing;
	private final Runnable action;

	GlassButton(int x, int y, int w, int h, Supplier<String> label, BooleanSupplier selected, Runnable action) {
		this(x, y, w, h, Style.TAB, label, () -> "", selected, () -> false, action);
	}

	private GlassButton(int x, int y, int w, int h, Style style, Supplier<String> label, Supplier<String> badge,
			BooleanSupplier selected, BooleanSupplier playing, Runnable action) {
		super(x, y, w, h, Component.literal(label.get()));
		this.style = style;
		this.label = label;
		this.badge = badge;
		this.selected = selected;
		this.playing = playing;
		this.action = action;
	}

	static GlassButton subtle(int x, int y, int w, int h, Supplier<String> label, Runnable action) {
		return new GlassButton(x, y, w, h, Style.SUBTLE, label, () -> "", () -> false, () -> false, action);
	}

	static GlassButton primary(int x, int y, int w, int h, Supplier<String> label, Runnable action) {
		return new GlassButton(x, y, w, h, Style.PRIMARY, label, () -> "", () -> false, () -> false, action);
	}

	static GlassButton track(int x, int y, int w, int h, Supplier<String> label, Supplier<String> badge,
			BooleanSupplier selected, BooleanSupplier playing, Runnable action) {
		return new GlassButton(x, y, w, h, Style.TRACK, label, badge, selected, playing, action);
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
			case TAB -> {
				if (isSelected) {
					Glass.pill(g, x, y, w, h, Glass.PILL_ACTIVE, Glass.PILL_ACTIVE_BORDER);
				} else if (hovered) {
					Glass.pill(g, x, y, w, h, Glass.ROW, Glass.ROW_BORDER);
				}
				int textColor = isSelected || hovered ? Glass.TEXT : Glass.MUTED;
				g.drawCenteredString(font, fit(font, label.get(), w - 10), x + w / 2, textY, textColor);
			}
			case SUBTLE -> {
				int fill = hovered ? Glass.ROW_HOVER : Glass.ROW;
				int border = hovered ? Glass.ROW_HOVER_BORDER : Glass.ROW_BORDER;
				Glass.pill(g, x, y, w, h, fill, border);
				g.drawCenteredString(font, fit(font, label.get(), w - 6), x + w / 2, textY, Glass.TEXT);
			}
			case PRIMARY -> {
				int fill = hovered ? Glass.PRIMARY_HOVER : Glass.PRIMARY;
				Glass.pill(g, x, y, w, h, fill, Glass.PRIMARY_HOVER);
				g.drawCenteredString(font, fit(font, label.get(), w - 12), x + w / 2, textY, Glass.PRIMARY_TEXT);
			}
			case TRACK -> {
				int fill = isSelected ? Glass.SELECTED : hovered ? Glass.ROW_HOVER : Glass.ROW;
				int border = isSelected ? Glass.SELECTED_BORDER : hovered ? Glass.ROW_HOVER_BORDER : Glass.ROW_BORDER;
				Glass.pill(g, x, y, w, h, fill, border);

				if (isSelected) {
					g.fill(x + 2, y + 4, x + 4, y + h - 4, Glass.ACCENT);
				}

				String tag = badge.get();
				int tagWidth = tag.isEmpty() ? 0 : font.width(tag);
				int textX = x + (isSelected ? 10 : 9);
				if (isSelected) {
					String icon = playing.getAsBoolean() ? "\u25B6" : "\u275A\u275A";
					g.drawString(font, icon, textX, textY, Glass.ACCENT, false);
					textX += font.width(icon) + 5;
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

	private static String fit(Font font, String text, int maxWidth) {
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
