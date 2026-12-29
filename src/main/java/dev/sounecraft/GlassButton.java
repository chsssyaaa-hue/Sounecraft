package dev.sounecraft;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

final class GlassButton extends AbstractWidget {
	private enum Kind {
		TAB,
		NAV,
		ROUND,
		TRACK
	}

	private final Kind kind;
	private final Supplier<String> label;
	private final Supplier<String> badge;
	private final Supplier<Identifier> icon;
	private final BooleanSupplier selected;
	private final Runnable action;

	private GlassButton(int x, int y, int w, int h, Kind kind, Supplier<String> label, Supplier<String> badge,
			Supplier<Identifier> icon, BooleanSupplier selected, Runnable action) {
		super(x, y, w, h, Component.literal(label.get()));
		this.kind = kind;
		this.label = label;
		this.badge = badge;
		this.icon = icon;
		this.selected = selected;
		this.action = action;
	}

	static GlassButton tab(int x, int y, int w, int h, String label, BooleanSupplier selected, Runnable action) {
		return new GlassButton(x, y, w, h, Kind.TAB, () -> label, () -> "", () -> null, selected, action);
	}

	static GlassButton nav(int x, int y, int w, int h, String label, Identifier icon, BooleanSupplier selected,
			Runnable action) {
		return new GlassButton(x, y, w, h, Kind.NAV, () -> label, () -> "", () -> icon, selected, action);
	}

	/** A circular icon button; "selected" gives it the brighter primary look. */
	static GlassButton round(int x, int y, int size, String narration, Supplier<Identifier> icon,
			boolean primary, Runnable action) {
		return new GlassButton(x, y, size, size, Kind.ROUND, () -> narration, () -> "", icon, () -> primary, action);
	}

	static GlassButton track(int x, int y, int w, int h, Supplier<String> label, Supplier<String> badge,
			BooleanSupplier selected, Runnable action) {
		return new GlassButton(x, y, w, h, Kind.TRACK, label, badge, () -> null, selected, action);
	}

	@Override
	protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
		boolean isSelected = selected.getAsBoolean();
		boolean hovered = isHoveredOrFocused();
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();
		int textY = y + (h - 8) / 2;
		Glass.Shape shape = isSelected ? Glass.ROW_ACTIVE : hovered ? Glass.ROW_HOVER : Glass.ROW;

		switch (kind) {
			case TAB -> {
				Glass.shape(g, shape, x, y, w, h);
				Glass.centered(g, label.get(), x + w / 2, textY, w - 8, Glass.NAVY, isSelected);
			}
			case NAV -> {
				if (isSelected || hovered) {
					Glass.shape(g, shape, x, y, w, h);
				}
				int size = Math.min(10, h - 4);
				Glass.icon(g, icon.get(), x + 6, y + (h - size) / 2, size, Glass.NAVY);
				int room = w - size - 14;
				String text = label.get();
				// Long names shrink a little on small screens instead of being cut off.
				float scale = Math.max(0.75f, Math.min(1f, (float) room / Glass.width(text, isSelected)));
				g.pose().pushMatrix();
				g.pose().translate(x + size + 10, y + (h - 8 * scale) / 2);
				g.pose().scale(scale, scale);
				Glass.text(g, Glass.fit(text, (int) (room / scale), isSelected), 0, 0, Glass.NAVY, isSelected);
				g.pose().popMatrix();
			}
			case ROUND -> {
				Glass.shape(g, shape, x, y, w, h);
				int size = w / 2;
				Glass.icon(g, icon.get(), x + (w - size) / 2, y + (h - size) / 2, size, Glass.NAVY);
			}
			case TRACK -> {
				Glass.shape(g, shape, x, y, w, h);
				String tag = isSelected ? "Selected" : badge.get();
				int tagWidth = Glass.width(tag, false);
				Glass.text(g, Glass.fit(label.get(), w - tagWidth - 28, isSelected), x + 10, textY, Glass.NAVY, isSelected);
				Glass.text(g, tag, x + w - tagWidth - 10, textY, isSelected ? Glass.ACCENT : Glass.SLATE, false);
			}
		}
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
