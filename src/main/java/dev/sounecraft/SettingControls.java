package dev.sounecraft;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The setting rows that are not plain buttons: an iOS style switch and the volume slider. */
final class SettingControls {
	private SettingControls() {
	}

	static final class Toggle extends AbstractWidget {
		private final Settings.Key key;
		private float knob;
		private long lastFrame = System.nanoTime();

		Toggle(int x, int y, int w, int h, Settings.Key key) {
			super(x, y, w, h, Component.literal(key.label));
			this.key = key;
			this.knob = Settings.on(key) ? 1 : 0;
		}

		@Override
		protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
			long now = System.nanoTime();
			float target = Settings.on(key) ? 1 : 0;
			knob += (target - knob) * (1 - (float) Math.exp(-(now - lastFrame) / 1e9 * 18));
			lastFrame = now;

			Glass.shape(g, isHoveredOrFocused() ? Glass.ROW_HOVER : Glass.ROW, getX(), getY(), getWidth(), getHeight());
			Glass.text(g, Glass.fit(key.label, getWidth() - 46, false), getX() + 10, getY() + (getHeight() - 8) / 2,
					Glass.NAVY, false);
			int x = getX() + getWidth() - 32;
			int y = getY() + (getHeight() - 14) / 2;
			Glass.texture(g, Glass.SWITCH_OFF, x, y, 24, 14);
			Glass.tinted(g, Glass.SWITCH_ON, x, y, 24, 14, Math.round(knob * 255) << 24 | 0xFFFFFF);
			// Whole pixels of the screen are smaller than GUI pixels, so move the matrix for a smooth slide.
			g.pose().pushMatrix();
			g.pose().translate(x + 1 + knob * 10, y + 1);
			Glass.texture(g, Glass.SWITCH_KNOB, 0, 0, 12, 12);
			g.pose().popMatrix();
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean doubled) {
			Settings.next(key);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	static final class Volume extends AbstractWidget {
		Volume(int x, int y, int w, int h) {
			super(x, y, w, h, Component.literal("Volume"));
		}

		private int barX() {
			return getX() + 52;
		}

		private int barWidth() {
			return getWidth() - 90;
		}

		@Override
		protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
			int textY = getY() + (getHeight() - 8) / 2;
			int middle = getY() + getHeight() / 2;
			int volume = Settings.volume();
			int filled = Math.round(barWidth() * volume / 100f);
			Glass.shape(g, Glass.ROW, getX(), getY(), getWidth(), getHeight());
			Glass.text(g, "Volume", getX() + 10, textY, Glass.NAVY, false);
			g.fill(barX(), middle - 2, barX() + barWidth(), middle + 2, Glass.TRACK);
			g.fill(barX(), middle - 2, barX() + filled, middle + 2, Glass.ACCENT);
			Glass.texture(g, Glass.SWITCH_KNOB, barX() + filled - 6, middle - 6, 12, 12);
			Glass.text(g, volume + "%", getX() + getWidth() - 32, textY, Glass.SLATE, false);
		}

		private void set(double mouseX) {
			Settings.setVolume((int) Math.round((mouseX - barX()) / barWidth() * 100));
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean doubled) {
			set(event.x());
		}

		@Override
		protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
			set(event.x());
		}

		@Override
		public void onRelease(MouseButtonEvent event) {
			Settings.save();
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
