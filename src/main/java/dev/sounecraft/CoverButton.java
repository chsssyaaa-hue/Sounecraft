package dev.sounecraft;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** One search result in the cover grid: the picture with its song name below. */
final class CoverButton extends AbstractWidget {
	private final Covers.Result result;
	private final Runnable action;

	CoverButton(int x, int y, int w, int h, Covers.Result result, Runnable action) {
		super(x, y, w, h, Component.literal(result.title() + " - " + result.artist()));
		this.result = result;
		this.action = action;
	}

	@Override
	protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
		if (isHoveredOrFocused()) {
			Glass.shape(g, Glass.ROW_HOVER, getX(), getY(), getWidth(), getHeight());
		}
		int size = Math.min(getWidth() - 4, getHeight() - 22);
		int center = getX() + getWidth() / 2;
		Glass.texture(g, result.preview(), center - size / 2, getY() + 2, size, size);
		Glass.centered(g, result.title(), center, getY() + size + 3, getWidth() - 2, Glass.NAVY, true);
		Glass.centered(g, result.artist(), center, getY() + size + 12, getWidth() - 2, Glass.SLATE, false);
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
