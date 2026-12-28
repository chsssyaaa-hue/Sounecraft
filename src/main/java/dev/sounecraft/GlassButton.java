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
	private final Supplier<String> label;
	private final BooleanSupplier selected;
	private final Runnable action;

	GlassButton(int x, int y, int w, int h, Supplier<String> label, BooleanSupplier selected, Runnable action) {
		super(x, y, w, h, Component.literal(label.get()));
		this.label = label;
		this.selected = selected;
		this.action = action;
	}

	@Override
	protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
		int color = selected.getAsBoolean() ? Glass.SELECTED : isHoveredOrFocused() ? Glass.ROW_HOVER : Glass.ROW;
		Glass.rounded(g, getX(), getY(), getWidth(), getHeight(), color);
		Font font = Minecraft.getInstance().font;
		String text = label.get();
		if (font.width(text) > getWidth() - 10) {
			text = font.plainSubstrByWidth(text, getWidth() - 10 - font.width("...")) + "...";
		}
		g.drawCenteredString(font, text, getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2, Glass.TEXT);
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
