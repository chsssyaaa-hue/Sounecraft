package dev.sounecraft;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.List;

/** Glass-styled music screen: header with pill tabs, track library card, and now-playing card. */
public class SounecraftScreen extends Screen {
	private static final String[] SOURCES = {"Offline", "Spotify", "YT Music"};
	private static final int ROW = 20;
	private static final int ROW_GAP = 3;
	private static final int CARD_GAP = 8;

	private final Screen parent;
	private final LocalPlayer player;
	private List<Path> tracks = List.of();
	private int source;
	private int page;
	private int pages = 1;
	private int ticks;
	private int left, top, panelWidth;
	private int tabBarY, tabBarW;
	private int cardsTop, cardsHeight;
	private int libX, libW, nowX, nowW;

	public SounecraftScreen(Screen parent, LocalPlayer player) {
		super(Component.literal("Sounecraft"));
		this.parent = parent;
		this.player = player;
	}

	@Override
	protected void init() {
		tracks = LocalPlayer.tracks();
		panelWidth = Math.min(width - 24, 460);
		left = (width - panelWidth) / 2;
		// Clears the Dynamic Island HUD pill at the top of the screen.
		top = 34;

		tabBarY = top + 24;
		int tabW = 58;
		int tabGap = 2;
		int tabPad = 3;
		tabBarW = SOURCES.length * tabW + (SOURCES.length - 1) * tabGap + tabPad * 2;

		cardsTop = tabBarY + 26;
		cardsHeight = Math.min(188, Math.max(118, height - cardsTop - 10));

		nowW = Math.min(144, Math.max(108, panelWidth / 3));
		libX = left;
		libW = panelWidth - nowW - CARD_GAP;
		nowX = libX + libW + CARD_GAP;

		// Close button in top-right header.
		addRenderableWidget(GlassButton.icon(left + panelWidth - 20, top + 1, 20, 18, "Close", () -> Glass.ICON_CLOSE, this::onClose));

		// Source pill tabs.
		for (int i = 0; i < SOURCES.length; i++) {
			int index = i;
			int x = left + tabPad + i * (tabW + tabGap);
			addRenderableWidget(new GlassButton(x, tabBarY + 2, tabW, 16,
					() -> SOURCES[index],
					() -> switch (index) {
						case 1 -> Glass.ICON_SOURCE_SPOTIFY;
						case 2 -> Glass.ICON_SOURCE_YT_MUSIC;
						default -> Glass.ICON_SOURCE_OFFLINE;
					},
					() -> source == index,
					() -> {
						source = index;
						rebuildWidgets();
					}));
		}

		// Prominent Play / Pause pill button inside the Now Playing card.
		int btnW = Math.min(92, nowW - 24);
		int btnX = nowX + (nowW - btnW) / 2;
		int btnY = cardsTop + cardsHeight - 30;
		addRenderableWidget(GlassButton.primary(btnX, btnY, btnW, 20,
				() -> player.isPlaying() ? "Pause" : "Play",
				() -> player.isPlaying() ? Glass.ICON_PAUSE : Glass.ICON_PLAY,
				player::toggle));

		if (source != 0) {
			pages = 1;
			return;
		}

		int listTop = cardsTop + 28;
		int listBottom = cardsTop + cardsHeight - 8;
		int step = ROW + ROW_GAP;
		int perPage = Math.max(1, (listBottom - listTop + ROW_GAP) / step);
		pages = Math.max(1, (tracks.size() + perPage - 1) / perPage);
		page = Math.min(page, pages - 1);

		for (int i = 0; i < perPage && page * perPage + i < tracks.size(); i++) {
			Path track = tracks.get(page * perPage + i);
			int rowY = listTop + i * step;
			addRenderableWidget(GlassButton.track(
					libX + 8, rowY, libW - 16, ROW,
					() -> LocalPlayer.nameOf(track),
					() -> formatOf(track),
					() -> track.equals(player.current()),
					player::isPlaying,
					() -> player.play(track)));
		}

		if (pages > 1) {
			int ctrlY = cardsTop + 6;
			addRenderableWidget(GlassButton.subtle(libX + libW - 68, ctrlY, 16, 15, () -> "<", () -> turn(-1)));
			addRenderableWidget(GlassButton.subtle(libX + libW - 24, ctrlY, 16, 15, () -> ">", () -> turn(1)));
		}
	}

	private void turn(int step) {
		page = Math.floorMod(page + step, pages);
		rebuildWidgets();
	}

	private static String formatOf(Path file) {
		String name = file.getFileName().toString();
		int dot = name.lastIndexOf('.');
		if (dot < 0 || dot == name.length() - 1) {
			return "";
		}
		return name.substring(dot + 1).toUpperCase(java.util.Locale.ROOT);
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

		// Header title & subtitle.
		g.drawString(font, "Sounecraft", left + 2, top + 1, Glass.TEXT);
		String subtitle = switch (source) {
			case 1 -> "Spotify";
			case 2 -> "YouTube Music";
			default -> "Offline library";
		};
		g.drawString(font, subtitle, left + 2, top + 11, Glass.SUBTLE, false);

		// Pill container behind source tabs.
		Glass.pill(g, left, tabBarY, tabBarW, 20, Glass.PILL_BG, Glass.PANEL_BORDER);

		// Main frosted glass cards rendered from exported PNG textures.
		Glass.texture(g, Glass.MAIN_PANEL_BG, libX, cardsTop, libW, cardsHeight);
		Glass.texture(g, Glass.MAIN_PANEL_FRAME, libX, cardsTop, libW, cardsHeight);
		Glass.texture(g, Glass.SIDEBAR_BG, nowX, cardsTop, nowW, cardsHeight);
		Glass.texture(g, Glass.SIDEBAR_FRAME, nowX, cardsTop, nowW, cardsHeight);

		renderLibraryCard(g);
		renderNowPlayingCard(g);
	}

	private void renderLibraryCard(GuiGraphics g) {
		int headerY = cardsTop + 9;
		int dividerY = cardsTop + 23;
		g.fill(libX + 10, dividerY, libX + libW - 10, dividerY + 1, Glass.DIVIDER);

		if (source != 0) {
			String name = source == 1 ? "Spotify" : "YouTube Music";
			g.drawString(font, name, libX + 10, headerY, Glass.TEXT, false);
			int centerX = libX + libW / 2;
			int midY = cardsTop + cardsHeight / 2;
			g.drawCenteredString(font, "Not connected", centerX, midY - 6, Glass.MUTED);
			g.drawCenteredString(font, "Available in a future update", centerX, midY + 6, Glass.SUBTLE);
			return;
		}

		String heading = "Tracks";
		g.drawString(font, heading, libX + 10, headerY, Glass.TEXT, false);
		String count = tracks.size() == 1 ? "1 song" : tracks.size() + " songs";
		g.drawString(font, count, libX + 10 + font.width(heading) + 6, headerY, Glass.SUBTLE, false);

		if (pages > 1) {
			String pageText = (page + 1) + "/" + pages;
			g.drawCenteredString(font, pageText, libX + libW - 38, headerY + 1, Glass.MUTED);
		}

		if (tracks.isEmpty()) {
			int centerX = libX + libW / 2;
			int midY = cardsTop + cardsHeight / 2;
			g.drawCenteredString(font, "No tracks yet", centerX, midY - 6, Glass.MUTED);
			g.drawCenteredString(font, "Add .mp3 or .ogg files to play", centerX, midY + 6, Glass.SUBTLE);
		}
	}

	private void renderNowPlayingCard(GuiGraphics g) {
		int centerX = nowX + nowW / 2;
		boolean isPlaying = player.isPlaying();
		Path active = player.current();

		// Album artwork placeholder card above track info.
		int artSize = Math.min(54, Math.max(40, cardsHeight - 108));
		int artX = centerX - artSize / 2;
		int artY = cardsTop + 14;
		int artFill = isPlaying ? Glass.SELECTED : Glass.ROW;
		int artBorder = isPlaying ? Glass.SELECTED_BORDER : Glass.PANEL_BORDER;
		Glass.card(g, artX - 1, artY - 1, artSize + 2, artSize + 2, artFill, artBorder);
		Glass.texture(g, Glass.ALBUM_PLACEHOLDER, artX, artY, artSize, artSize);

		// Track title & state.
		int titleY = artY + artSize + 10;
		String title = player.title();
		String clipped = font.width(title) > nowW - 18
				? font.plainSubstrByWidth(title, nowW - 18 - font.width("...")) + "..."
				: title;
		g.drawCenteredString(font, clipped, centerX, titleY, Glass.TEXT);

		String state;
		int stateColor = Glass.SUBTLE;
		if (isPlaying) {
			state = "Playing";
			stateColor = Glass.ACCENT;
		} else if (active != null && title.equals(LocalPlayer.nameOf(active))) {
			state = "Paused";
			stateColor = Glass.MUTED;
		} else {
			state = "Offline";
		}
		g.drawCenteredString(font, state, centerX, titleY + 11, stateColor);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}
}
