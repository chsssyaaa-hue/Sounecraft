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
	private static final int GAP = 8;
	/** Keeps the window below the Dynamic Island. */
	private static final int TOP_SPACE = 36;
	private static final int ROW = 20;
	private static final int ROW_GAP = 3;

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
	private int left, top, windowWidth, windowHeight, sidebar;
	private int contentX, contentWidth, cardX, cardWidth, cardTop, cardHeight, artSize, artY;

	public SounecraftScreen(Screen parent, LocalPlayer player) {
		super(Component.literal("Sounecraft"));
		this.parent = parent;
		this.player = player;
	}

	@Override
	protected void init() {
		tracks = LocalPlayer.tracks();

		int available = height - TOP_SPACE - 4;
		// About three quarters of the screen height, but never too small to use.
		windowHeight = Math.min(available, Math.max(210, height * 72 / 100));
		windowWidth = windowHeight * 8 / 5;
		if (windowWidth > width - 8) {
			windowWidth = width - 8;
			windowHeight = windowWidth * DESIGN_HEIGHT / DESIGN_WIDTH;
		}
		left = (width - windowWidth) / 2;
		top = TOP_SPACE + Math.max(0, (available - windowHeight) / 2);
		sidebar = windowWidth * DESIGN_SIDEBAR / DESIGN_WIDTH;
		cardWidth = Math.max(96, windowWidth * 27 / 100);
		cardX = left + windowWidth - GAP - cardWidth;
		cardTop = top + 28;
		cardHeight = windowHeight - 28 - GAP;
		contentX = left + sidebar + GAP;
		contentWidth = cardX - GAP - contentX;

		int navTop = top + 26;
		int navStep = Math.min(ROW + ROW_GAP, (windowHeight - 30) / Page.values().length);
		for (Page entry : Page.values()) {
			addRenderableWidget(GlassButton.nav(left + 5, navTop + entry.ordinal() * navStep, sidebar - 8, navStep - 2,
					entry.label, Glass.navIcon(entry.icon), () -> current == entry, () -> {
				current = entry;
				rebuildWidgets();
			}));
		}

		addRenderableWidget(GlassButton.round(left + windowWidth - GAP - 18, top + 6, 18, "Close",
				() -> Glass.ICON_CLOSE, false, this::onClose));

		// Now Playing card: artwork, names, progress, then previous / play / next.
		artSize = Math.max(24, Math.min(cardWidth - 24, cardHeight - 88));
		artY = cardTop + Math.max(6, (cardHeight - artSize - 78) / 2);
		int controlsY = artY + artSize + 48;
		int center = cardX + cardWidth / 2;
		addRenderableWidget(GlassButton.round(center - 40, controlsY + 3, 20, "Previous",
				() -> Glass.ICON_PREVIOUS, false, () -> player.skip(-1)));
		addRenderableWidget(GlassButton.round(center - 13, controlsY, 26, "Play or pause",
				() -> player.isPlaying() ? Glass.ICON_PAUSE : Glass.ICON_PLAY, true, player::toggle));
		addRenderableWidget(GlassButton.round(center + 20, controlsY + 3, 20, "Next",
				() -> Glass.ICON_NEXT, false, () -> player.skip(1)));

		pages = 1;
		if (current == Page.LIBRARY) {
			addLibraryWidgets();
		}
	}

	private void addLibraryWidgets() {
		int tabWidth = Math.min(64, (contentWidth - 4) / SOURCES.length);
		for (int i = 0; i < SOURCES.length; i++) {
			int index = i;
			addRenderableWidget(GlassButton.tab(contentX + i * (tabWidth + 2), top + 28, tabWidth, 18,
					SOURCES[index], () -> source == index, () -> {
				source = index;
				rebuildWidgets();
			}));
		}
		if (source != 0) {
			return;
		}

		int listTop = top + 66;
		int step = ROW + ROW_GAP;
		int perPage = Math.max(1, (top + windowHeight - GAP - listTop + ROW_GAP) / step);
		pages = Math.max(1, (tracks.size() + perPage - 1) / perPage);
		page = Math.min(page, pages - 1);
		for (int i = 0; i < perPage && page * perPage + i < tracks.size(); i++) {
			Path track = tracks.get(page * perPage + i);
			addRenderableWidget(GlassButton.track(contentX, listTop + i * step, contentWidth, ROW,
					() -> LocalPlayer.nameOf(track), () -> formatOf(track),
					() -> track.equals(player.current()), () -> player.play(track)));
		}
		if (pages > 1) {
			int right = contentX + contentWidth;
			addRenderableWidget(GlassButton.tab(right - 58, top + 49, 16, 14, "<", () -> false, () -> turn(-1)));
			addRenderableWidget(GlassButton.tab(right - 16, top + 49, 16, 14, ">", () -> false, () -> turn(1)));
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

	/** No blur or tint: the world stays untouched outside the window, as the design asks. */
	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		Glass.shape(g, Glass.WINDOW, left, top, windowWidth, windowHeight);
		Glass.shape(g, Glass.PANEL, cardX, cardTop, cardWidth, cardHeight);
		g.fill(left + sidebar, top + 10, left + sidebar + 1, top + windowHeight - 10, Glass.TRACK);

		Glass.text(g, "Sounecraft", left + 11, top + 10, Glass.NAVY, true);
		Glass.text(g, current.label, contentX, top + 10, Glass.NAVY, true);

		renderNowPlaying(g);
		switch (current) {
			case HOME -> renderHome(g);
			case LIBRARY -> renderLibrary(g);
			case LYRICS -> renderMessage(g, "Lyrics Unavailable", "Lyrics support comes later");
			case ABOUT -> renderMessage(g, "Sounecraft " + version(), "In-game music experience");
			default -> renderMessage(g, current.label, "Not available yet");
		}
	}

	private void renderNowPlaying(GuiGraphics g) {
		int center = cardX + cardWidth / 2;
		Glass.texture(g, Glass.ALBUM_PLACEHOLDER, center - artSize / 2, artY, artSize, artSize);
		Glass.centered(g, player.displayTitle(), center, artY + artSize + 6, cardWidth - 10, Glass.NAVY, true);
		Glass.centered(g, player.artist(), center, artY + artSize + 18, cardWidth - 10, Glass.SLATE, false);

		float duration = player.duration();
		float position = Math.min(player.position(), duration);
		int barX = cardX + 10;
		int barWidth = cardWidth - 20;
		int barY = artY + artSize + 31;
		g.fill(barX, barY, barX + barWidth, barY + 2, Glass.TRACK);
		if (duration > 0) {
			g.fill(barX, barY, barX + Math.round(barWidth * position / duration), barY + 2, Glass.NAVY);
		}
		String total = clock(duration);
		Glass.text(g, clock(position), barX, barY + 4, Glass.SLATE, false);
		Glass.text(g, total, barX + barWidth - Glass.width(total, false), barY + 4, Glass.SLATE, false);
	}

	private static String clock(float seconds) {
		int whole = (int) seconds;
		return String.format(Locale.ROOT, "%d:%02d", whole / 60, whole % 60);
	}

	private void renderHome(GuiGraphics g) {
		String offline = tracks.size() == 1 ? "1 song" : tracks.size() + " songs";
		String[][] rows = {{"Offline Music", offline}, {"Spotify", "Not connected"}, {"YouTube Music", "Not connected"}};
		int y = top + 28;
		for (String[] row : rows) {
			Glass.shape(g, Glass.ROW, contentX, y, contentWidth, 32);
			Glass.text(g, Glass.fit(row[0], contentWidth - 16, true), contentX + 9, y + 6, Glass.NAVY, true);
			Glass.text(g, Glass.fit(row[1], contentWidth - 16, false), contentX + 9, y + 18, Glass.SLATE, false);
			y += 36;
		}
	}

	private void renderLibrary(GuiGraphics g) {
		if (source != 0) {
			renderMessage(g, source == 1 ? "Spotify: Not connected" : "YouTube Music: Not connected",
					"Not available yet");
			return;
		}
		Glass.text(g, tracks.size() == 1 ? "1 song" : tracks.size() + " songs", contentX, top + 52, Glass.SLATE, false);
		if (pages > 1) {
			Glass.centered(g, (page + 1) + "/" + pages, contentX + contentWidth - 29, top + 52, 24, Glass.SLATE, false);
		}
		if (tracks.isEmpty()) {
			renderMessage(g, "No tracks yet", "Add .mp3, .m4a or .ogg files");
		}
	}

	private void renderMessage(GuiGraphics g, String heading, String detail) {
		int centerX = contentX + contentWidth / 2;
		int midY = top + windowHeight / 2;
		Glass.centered(g, heading, centerX, midY - 10, contentWidth, Glass.NAVY, true);
		Glass.centered(g, detail, centerX, midY + 4, contentWidth, Glass.SLATE, false);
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
