package dev.sounecraft;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.List;

/** Sources on the left, the library in the middle, the player along the bottom. */
public class SounecraftScreen extends Screen {
	private static final String[] SOURCES = {"Offline", "Spotify", "YT Music"};
	private static final int ROW = 20;
	private static final int SIDE = 80;

	private final Screen parent;
	private final LocalPlayer player;
	private List<Path> tracks = List.of();
	private int source;
	private int page;
	private int ticks;
	private int left, top, panelWidth, panelHeight;

	public SounecraftScreen(Screen parent, LocalPlayer player) {
		super(Component.literal("Sounecraft"));
		this.parent = parent;
		this.player = player;
	}

	@Override
	protected void init() {
		tracks = LocalPlayer.tracks();
		panelWidth = Math.min(width - 16, 420);
		// Leaves room for the Dynamic Island above the panel.
		panelHeight = Math.min(height - 42, 240);
		left = (width - panelWidth) / 2;
		top = 36;

		for (int i = 0; i < SOURCES.length; i++) {
			int index = i;
			addRenderableWidget(new GlassButton(left + 6, top + 24 + i * 24, SIDE - 12, ROW,
					() -> SOURCES[index], () -> source == index, () -> {
				source = index;
				rebuildWidgets();
			}));
		}
		addRenderableWidget(new GlassButton(left + panelWidth - 22, top + 6, 16, 16, () -> "X", () -> false, this::onClose));

		int barTop = top + panelHeight - 30;
		addRenderableWidget(new GlassButton(left + panelWidth - 66, barTop + 5, 60, ROW,
				() -> player.isPlaying() ? "Pause" : "Play", () -> false, player::toggle));

		if (source != 0) {
			return;
		}
		int perPage = Math.max(1, (panelHeight - 60) / (ROW + 2));
		int pages = Math.max(1, (tracks.size() + perPage - 1) / perPage);
		page = Math.min(page, pages - 1);
		int listX = left + SIDE;
		for (int i = 0; i < perPage && page * perPage + i < tracks.size(); i++) {
			Path track = tracks.get(page * perPage + i);
			addRenderableWidget(new GlassButton(listX, top + 24 + i * (ROW + 2), panelWidth - SIDE - 6, ROW,
					() -> LocalPlayer.nameOf(track), () -> track.equals(player.current()), () -> player.play(track)));
		}
		if (pages > 1) {
			addRenderableWidget(new GlassButton(left + panelWidth - 68, top + 6, 20, 16, () -> "<", () -> false, () -> turn(-1, pages)));
			addRenderableWidget(new GlassButton(left + panelWidth - 46, top + 6, 20, 16, () -> ">", () -> false, () -> turn(1, pages)));
		}
	}

	private void turn(int step, int pages) {
		page = Math.floorMod(page + step, pages);
		rebuildWidgets();
	}

	/** Picks up files added, moved or deleted while the screen is open. */
	@Override
	public void tick() {
		if (++ticks % 40 == 0 && !LocalPlayer.tracks().equals(tracks)) {
			rebuildWidgets();
		}
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		super.renderBackground(g, mouseX, mouseY, delta);
		Glass.rounded(g, left, top, panelWidth, panelHeight, Glass.PANEL);
		int barTop = top + panelHeight - 30;
		Glass.rounded(g, left, barTop, panelWidth, 30, Glass.PANEL);

		g.drawString(font, "Sounecraft", left + 8, top + 8, Glass.TEXT);
		g.drawString(font, font.plainSubstrByWidth(player.title(), panelWidth - 84), left + 10, barTop + 11, Glass.TEXT);

		int x = left + SIDE;
		if (source != 0) {
			g.drawString(font, source == 1 ? "Spotify" : "YouTube Music", x, top + 28, Glass.TEXT);
			g.drawString(font, "Not connected", x, top + 42, Glass.MUTED);
			g.drawString(font, "Not available in this version yet.", x, top + 54, Glass.MUTED);
		} else {
			g.drawString(font, "Library (" + tracks.size() + ")", x, top + 8, Glass.MUTED);
			if (tracks.isEmpty()) {
				g.drawString(font, "Put .mp3 or .ogg files in", x, top + 28, Glass.MUTED);
				g.drawString(font, "Sounecraft/Music", x, top + 40, Glass.TEXT);
			}
		}
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}
}
