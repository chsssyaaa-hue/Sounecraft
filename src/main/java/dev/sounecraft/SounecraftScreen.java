package dev.sounecraft;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** One glass window: navigation sidebar on the left, page content on the right. */
public class SounecraftScreen extends Screen {
	// Proportions of the exported 1152x760 window and its 240px sidebar.
	private static final int DESIGN_WIDTH = 1152;
	private static final int DESIGN_HEIGHT = 760;
	private static final int DESIGN_SIDEBAR = 240;
	/** Keeps the window below the Dynamic Island. */
	private static final int TOP_SPACE = 36;
	private static final int ROW = 20;
	private static final int ROW_GAP = 3;
	private static final int PLAYER_BAR = 28;

	private static final String[] SOURCES = {"Offline", "Spotify", "YT Music"};

	private enum Page {
		HOME("Home", "home"),
		LIBRARY("Music Library", "music_library"),
		PLAYLISTS("Playlists", "playlists"),
		LYRICS("Lyrics", "lyrics"),
		SETTINGS("Settings", "settings"),
		HELP("Help & Support", "help_support"),
		ABOUT("About Sounecraft", "about"),
		CHANGELOG("Changelog", "changelog");

		final String label;
		final String icon;

		Page(String label, String icon) {
			this.label = label;
			this.icon = icon;
		}
	}

	private final Screen parent;
	private final LocalPlayer player;
	private Page current = Page.HOME;
	private List<Path> tracks = List.of();
	private int source;
	private int page;
	private int pages = 1;
	private int ticks;
	private int left, top, windowWidth, windowHeight, sidebar, pad;
	private int contentX, contentWidth, barTop;

	public SounecraftScreen(Screen parent, LocalPlayer player) {
		super(Component.literal("Sounecraft"));
		this.parent = parent;
		this.player = player;
	}

	@Override
	protected void init() {
		tracks = LocalPlayer.tracks();

		windowHeight = height - TOP_SPACE - 4;
		windowWidth = windowHeight * DESIGN_WIDTH / DESIGN_HEIGHT;
		if (windowWidth > width - 8) {
			windowWidth = width - 8;
			windowHeight = windowWidth * DESIGN_HEIGHT / DESIGN_WIDTH;
		}
		left = (width - windowWidth) / 2;
		top = TOP_SPACE;
		sidebar = windowWidth * DESIGN_SIDEBAR / DESIGN_WIDTH;
		pad = Math.max(6, windowWidth * 24 / DESIGN_WIDTH);
		contentX = left + sidebar + pad;
		contentWidth = windowWidth - sidebar - pad * 2;
		barTop = top + windowHeight - pad - PLAYER_BAR;

		int navTop = top + 22;
		int navStep = Math.min(ROW + ROW_GAP, (windowHeight - 26) / Page.values().length);
		for (Page entry : Page.values()) {
			addRenderableWidget(GlassButton.nav(left + 4, navTop + entry.ordinal() * navStep, sidebar - 8, navStep - 2,
					entry.label, Glass.navIcon(entry.icon), () -> current == entry, () -> {
				current = entry;
				rebuildWidgets();
			}));
		}

		addRenderableWidget(GlassButton.icon(left + windowWidth - pad - 16, top + 5, 16, 16, "Close",
				() -> Glass.ICON_CLOSE, this::onClose));
		addRenderableWidget(GlassButton.primary(contentX + contentWidth - 70, barTop + 4, 66, 20,
				() -> player.isPlaying() ? "Pause" : "Play",
				() -> player.isPlaying() ? Glass.ICON_PAUSE : Glass.ICON_PLAY,
				player::toggle));

		pages = 1;
		if (current == Page.LIBRARY) {
			addLibraryWidgets();
		}
	}

	private void addLibraryWidgets() {
		int tabWidth = Math.min(64, (contentWidth - 4) / SOURCES.length);
		for (int i = 0; i < SOURCES.length; i++) {
			int index = i;
			addRenderableWidget(new GlassButton(contentX + i * (tabWidth + 2), top + 24, tabWidth, 16,
					() -> SOURCES[index], () -> source == index, () -> {
				source = index;
				rebuildWidgets();
			}));
		}
		if (source != 0) {
			return;
		}

		int listTop = top + 56;
		int step = ROW + ROW_GAP;
		int perPage = Math.max(1, (barTop - 4 - listTop + ROW_GAP) / step);
		pages = Math.max(1, (tracks.size() + perPage - 1) / perPage);
		page = Math.min(page, pages - 1);
		for (int i = 0; i < perPage && page * perPage + i < tracks.size(); i++) {
			Path track = tracks.get(page * perPage + i);
			addRenderableWidget(GlassButton.track(contentX, listTop + i * step, contentWidth, ROW,
					() -> LocalPlayer.nameOf(track), () -> formatOf(track),
					() -> track.equals(player.current()), player::isPlaying, () -> player.play(track)));
		}
		if (pages > 1) {
			int right = contentX + contentWidth;
			addRenderableWidget(GlassButton.subtle(right - 60, top + 42, 16, 12, () -> "<", () -> turn(-1)));
			addRenderableWidget(GlassButton.subtle(right - 16, top + 42, 16, 12, () -> ">", () -> turn(1)));
		}
	}

	private void turn(int step) {
		page = Math.floorMod(page + step, pages);
		rebuildWidgets();
	}

	private static String formatOf(Path file) {
		String name = file.getFileName().toString();
		return name.substring(name.lastIndexOf('.') + 1).toUpperCase(Locale.ROOT);
	}

	/** Picks up files added, moved or deleted while the screen is open. */
	@Override
	public void tick() {
		if (++ticks % 40 == 0 && !LocalPlayer.tracks().equals(tracks)) {
			tracks = LocalPlayer.tracks();
			rebuildWidgets();
		}
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		super.renderBackground(g, mouseX, mouseY, delta);

		Glass.texture(g, Glass.MAIN_PANEL_BG, left, top, windowWidth, windowHeight);
		Glass.texture(g, Glass.SIDEBAR_BG, left, top, sidebar, windowHeight);
		Glass.texture(g, Glass.SIDEBAR_FRAME, left, top, sidebar, windowHeight);
		Glass.texture(g, Glass.MAIN_PANEL_FRAME, left, top, windowWidth, windowHeight);

		g.drawString(font, "Sounecraft", left + 8, top + 8, Glass.TEXT, false);
		g.drawString(font, current.label, contentX, top + 9, Glass.TEXT, false);

		// Player bar, available on every page.
		g.fill(contentX, barTop - 1, contentX + contentWidth, barTop, Glass.DIVIDER);
		Glass.texture(g, Glass.ALBUM_PLACEHOLDER, contentX, barTop + 4, 20, 20);
		int textWidth = contentWidth - 26 - 74;
		g.drawString(font, GlassButton.fit(font, player.displayTitle(), textWidth), contentX + 26, barTop + 5, Glass.TEXT, false);
		g.drawString(font, GlassButton.fit(font, player.artist(), textWidth), contentX + 26, barTop + 16, Glass.MUTED, false);

		switch (current) {
			case HOME -> renderHome(g);
			case LIBRARY -> renderLibrary(g);
			case LYRICS -> renderLyrics(g);
			case ABOUT -> renderMessage(g, "Sounecraft " + version(), "In-game music experience");
			default -> renderMessage(g, current.label, "Not available yet");
		}
	}

	private void renderHome(GuiGraphics g) {
		int centerX = contentX + contentWidth / 2;
		int space = barTop - (top + 24);
		int art = Math.max(32, Math.min(96, space - 40));
		int artY = top + 24 + (space - art - 30) / 2;
		Glass.texture(g, Glass.ALBUM_PLACEHOLDER, centerX - art / 2, artY, art, art);
		g.drawCenteredString(font, GlassButton.fit(font, player.displayTitle(), contentWidth), centerX, artY + art + 6, Glass.TEXT);
		g.drawCenteredString(font, GlassButton.fit(font, player.artist(), contentWidth), centerX, artY + art + 18, Glass.MUTED);
	}

	private void renderLibrary(GuiGraphics g) {
		if (source != 0) {
			renderMessage(g, source == 1 ? "Spotify: Not connected" : "YouTube Music: Not connected",
					"Not available yet");
			return;
		}
		g.drawString(font, tracks.size() == 1 ? "1 song" : tracks.size() + " songs", contentX, top + 44, Glass.SUBTLE, false);
		if (pages > 1) {
			g.drawCenteredString(font, (page + 1) + "/" + pages, contentX + contentWidth - 30, top + 44, Glass.MUTED);
		}
		if (tracks.isEmpty()) {
			renderMessage(g, "No tracks yet", "Add .mp3 or .ogg files to play");
		}
	}

	private void renderLyrics(GuiGraphics g) {
		// The 480x160 placeholder, kept at 3:1.
		int w = Math.min(180, contentWidth);
		int h = w / 3;
		int x = contentX + (contentWidth - w) / 2;
		int y = top + 24 + (barTop - top - 24 - h) / 2;
		Glass.texture(g, Glass.LYRICS_PLACEHOLDER, x, y, w, h);
		g.drawCenteredString(font, "Lyrics Unavailable", x + w / 2, y + (h - 8) / 2, Glass.TEXT);
	}

	private void renderMessage(GuiGraphics g, String heading, String detail) {
		int centerX = contentX + contentWidth / 2;
		int midY = (top + 24 + barTop) / 2;
		g.drawCenteredString(font, GlassButton.fit(font, heading, contentWidth), centerX, midY - 10, Glass.TEXT);
		g.drawCenteredString(font, GlassButton.fit(font, detail, contentWidth), centerX, midY + 4, Glass.SUBTLE);
	}

	private static String version() {
		return FabricLoader.getInstance().getModContainer("sounecraft")
				.map(mod -> mod.getMetadata().getVersion().getFriendlyString())
				.orElse("");
	}

	/** Redraws the island above the blurred background so it stays sharp. */
	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		super.render(g, mouseX, mouseY, delta);
		DynamicIsland.render(g, player);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}
}
