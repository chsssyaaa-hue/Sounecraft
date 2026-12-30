package dev.sounecraft;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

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
	private Path lyricsTrack;
	private EditBox searchBox;
	private String query = "";
	private int resultPage;
	private int settingsPage;
	/** The cover search takes over the content area until a page is chosen again. */
	private boolean coverMode;
	private Path coverTrack;
	private String coverQuery = "";
	private int coverPage;
	private int coverRevision;
	private Library.Playlist openPlaylist;
	private boolean addingSongs;
	private boolean confirmDelete;
	private String newName = "";
	private int listPage;
	private int lyricsRevision;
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
		Library.sync(tracks);

		int available = height - TOP_SPACE - 4;
		// About three quarters of the screen height, but never too small to use.
		int percent = switch (Settings.get(Settings.Key.MENU_SIZE)) {
			case "Small" -> 62;
			case "Large" -> 86;
			default -> 72;
		};
		windowHeight = Math.min(available, Math.max(percent < 72 ? 190 : 210, height * percent / 100));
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
				coverMode = false;
				current = entry;
				openPlaylist = null;
				listPage = 0;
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

		lyricsRevision = Lyrics.revision();
		if (!Objects.equals(lyricsTrack, player.current())) {
			lyricsTrack = player.current();
			query = lyricsTrack == null ? "" : LyricsText.query(LocalPlayer.nameOf(lyricsTrack));
			resultPage = 0;
		}
		coverRevision = Covers.revision();
		if (player.current() != null) {
			addRenderableWidget(GlassButton.tab(left + windowWidth - GAP - 62, top + 6, 40, 18, "Cover",
					() -> coverMode, () -> {
				coverMode = !coverMode;
				rebuildWidgets();
			}));
		}
		pages = 1;
		if (coverMode && player.current() != null) {
			addCoverWidgets(player.current());
			return;
		}
		if (current == Page.LYRICS) {
			addLyricsWidgets();
		}
		if (current == Page.SETTINGS) {
			addSettingsWidgets();
		}
		if (current == Page.LIBRARY) {
			addLibraryWidgets();
		}
		if (current == Page.PLAYLISTS) {
			addPlaylistWidgets();
		}
		if (current == Page.HELP || current == Page.CHANGELOG) {
			addTextPager();
		}
	}

	private void addCoverWidgets(Path track) {
		if (!track.equals(coverTrack)) {
			coverTrack = track;
			coverQuery = LyricsText.query(LocalPlayer.nameOf(track));
			coverPage = 0;
		}
		EditBox box = new EditBox(font, contentX, top + 28, contentWidth - 54, 16, Component.literal("Song and artist"));
		box.setMaxLength(150);
		box.setValue(coverQuery);
		box.setResponder(value -> coverQuery = value);
		addRenderableWidget(box);
		addRenderableWidget(GlassButton.tab(contentX + contentWidth - 50, top + 27, 50, 18, "Search",
				() -> false, () -> {
			coverPage = 0;
			Covers.search(track, coverQuery);
		}));

		List<Covers.Result> results = Covers.results(track);
		int listTop = top + 58;
		int bottom = top + windowHeight - GAP - 14;
		int columns = 3;
		int cellWidth = contentWidth / columns;
		int rows = Math.max(1, (bottom - listTop) / (cellWidth + 18));
		int cellHeight = Math.min(cellWidth + 18, (bottom - listTop) / rows);
		int perPage = columns * rows;
		int count = Math.max(1, (results.size() + perPage - 1) / perPage);
		coverPage = Math.min(coverPage, count - 1);
		for (int i = 0; i < perPage && coverPage * perPage + i < results.size(); i++) {
			Covers.Result result = results.get(coverPage * perPage + i);
			addRenderableWidget(new CoverButton(contentX + i % columns * cellWidth, listTop + i / columns * cellHeight,
					cellWidth - 2, cellHeight - 2, result, () -> Covers.choose(track, result, player)));
		}
		if (count > 1) {
			addRenderableWidget(GlassButton.tab(contentX, bottom, 24, 14, "<", () -> false, () -> {
				coverPage = Math.floorMod(coverPage - 1, count);
				rebuildWidgets();
			}));
			addRenderableWidget(GlassButton.tab(contentX + contentWidth - 24, bottom, 24, 14, ">", () -> false, () -> {
				coverPage = Math.floorMod(coverPage + 1, count);
				rebuildWidgets();
			}));
		}
	}

	/** Either the search form with its results, or the controls for the saved choice. */
	private void addLyricsWidgets() {
		Path track = lyricsTrack;
		if (track == null) {
			return;
		}
		int bottom = top + windowHeight - GAP - 18;
		if (Lyrics.choice(track) != null) {
			int w = (contentWidth - 8) / 3;
			addRenderableWidget(GlassButton.tab(contentX, bottom, w, 18, "- 0.5s",
					() -> false, () -> Lyrics.shift(track, -0.5f)));
			addRenderableWidget(GlassButton.tab(contentX + w + 4, bottom, w, 18, "+ 0.5s",
					() -> false, () -> Lyrics.shift(track, 0.5f)));
			addRenderableWidget(GlassButton.tab(contentX + (w + 4) * 2, bottom, w, 18, "Change",
					() -> false, () -> Lyrics.remove(track)));
			return;
		}

		searchBox = new EditBox(font, contentX, top + 28, contentWidth - 54, 16, Component.literal("Song and artist"));
		searchBox.setMaxLength(150);
		searchBox.setValue(query);
		searchBox.setResponder(value -> query = value);
		addRenderableWidget(searchBox);
		addRenderableWidget(GlassButton.tab(contentX + contentWidth - 50, top + 27, 50, 18, "Search",
				() -> false, () -> {
			resultPage = 0;
			Lyrics.search(track, query);
		}));

		List<Lyrics.Result> results = Lyrics.results(track);
		int listTop = top + 50;
		int step = ROW + ROW_GAP;
		int perPage = Math.max(1, (bottom - 2 - listTop) / step);
		int resultPages = Math.max(1, (results.size() + perPage - 1) / perPage);
		resultPage = Math.min(resultPage, resultPages - 1);
		for (int i = 0; i < perPage && resultPage * perPage + i < results.size(); i++) {
			Lyrics.Result result = results.get(resultPage * perPage + i);
			String label = result.title() + " - " + result.artist();
			String badge = clock(result.duration()) + (result.synced() != null ? " Synced" : " Text");
			addRenderableWidget(GlassButton.track(contentX, listTop + i * step, contentWidth, ROW,
					() -> label, () -> badge, () -> false, () -> Lyrics.choose(track, result)));
		}
		if (resultPages > 1) {
			addRenderableWidget(GlassButton.tab(contentX, bottom + 2, 24, 14, "<", () -> false, () -> {
				resultPage = Math.floorMod(resultPage - 1, resultPages);
				rebuildWidgets();
			}));
			addRenderableWidget(GlassButton.tab(contentX + contentWidth - 24, bottom + 2, 24, 14, ">", () -> false, () -> {
				resultPage = Math.floorMod(resultPage + 1, resultPages);
				rebuildWidgets();
			}));
		}
	}

	private void renderLyrics(GuiGraphics g) {
		if (lyricsTrack == null) {
			renderMessage(g, "Lyrics Unavailable", "Play a song first");
			return;
		}
		int centerX = contentX + contentWidth / 2;
		Lyrics.Choice choice = Lyrics.choice(lyricsTrack);
		if (choice == null) {
			String status = Lyrics.status(lyricsTrack);
			if (Lyrics.results(lyricsTrack).isEmpty()) {
				renderMessage(g, status.isEmpty() ? "Lyrics Unavailable" : status, "Search, then tap the right song");
			}
			return;
		}

		Glass.centered(g, choice.title + " - " + choice.artist, centerX, top + 26, contentWidth, Glass.SLATE, false);
		int middle = top + windowHeight / 2;
		List<LyricsText.Line> lines = choice.lines();
		if (lines.isEmpty()) {
			// No time stamps: show the beginning of the text.
			int y = top + 40;
			for (String line : choice.plain.split("\\R")) {
				if (y > top + windowHeight - 40) {
					break;
				}
				Glass.centered(g, line, centerX, y, contentWidth, Glass.NAVY, false);
				y += 11;
			}
			return;
		}
		int index = LyricsText.indexAt(lines, player.position() - choice.offset);
		if (index > 0) {
			Glass.centered(g, lines.get(index - 1).text(), centerX, middle - 30, contentWidth, Glass.SLATE, false);
		}
		String sung = player.lyricLine();
		var wrapped = Glass.wrap(sung == null ? "" : sung, contentWidth, true, 3);
		LocalPlayer.Sung now = player.sung();
		float enter = now == null || !Settings.on(Settings.Key.ANIMATION) ? 1 : Math.max(0, Math.min(1, now.age() / 0.25f));
		int y = middle - wrapped.size() * 6 + Math.round((1 - enter) * 10);
		int color = Math.max(8, Math.round(enter * 255)) << 24 | Glass.NAVY & 0xFFFFFF;
		for (String line : wrapped) {
			Glass.centered(g, line, centerX, y, contentWidth, color, true);
			y += 12;
		}
		if (index + 1 < lines.size()) {
			Glass.centered(g, lines.get(index + 1).text(), centerX, middle + 24, contentWidth, Glass.SLATE, false);
		}
		Glass.centered(g, String.format(Locale.ROOT, "Offset %+.1fs", choice.offset), centerX,
				top + windowHeight - GAP - 30, contentWidth, Glass.SLATE, false);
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

	/** One button per option; tapping it moves to the next value. */
	private void addSettingsWidgets() {
		Settings.Key[] keys = Settings.Key.values();
		int listTop = top + 28;
		int step = ROW + ROW_GAP;
		int perPage = Math.max(1, (top + windowHeight - GAP - 18 - listTop) / step);
		int count = (keys.length + perPage - 1) / perPage;
		settingsPage = Math.min(settingsPage, count - 1);
		for (int i = 0; i < perPage && settingsPage * perPage + i < keys.length; i++) {
			Settings.Key key = keys[settingsPage * perPage + i];
			int y = listTop + i * step;
			if (key == Settings.Key.VOLUME) {
				addRenderableWidget(new SettingControls.Volume(contentX, y, contentWidth, ROW));
			} else if (Settings.isSwitch(key)) {
				addRenderableWidget(new SettingControls.Toggle(contentX, y, contentWidth, ROW, key));
			} else {
				addRenderableWidget(GlassButton.track(contentX, y, contentWidth, ROW,
						() -> key.label, () -> Settings.get(key), () -> false, () -> {
					Settings.next(key);
					// The menu size changes the whole layout.
					rebuildWidgets();
				}));
			}
		}
		if (count > 1) {
			int bottom = top + windowHeight - GAP - 14;
			addRenderableWidget(GlassButton.tab(contentX, bottom, 24, 14, "<", () -> false, () -> {
				settingsPage = Math.floorMod(settingsPage - 1, count);
				rebuildWidgets();
			}));
			addRenderableWidget(GlassButton.tab(contentX + contentWidth - 24, bottom, 24, 14, ">", () -> false, () -> {
				settingsPage = Math.floorMod(settingsPage + 1, count);
				rebuildWidgets();
			}));
		}
	}

	/** A page of rows with arrows underneath when they do not all fit. */
	private void addRows(int listTop, int size, java.util.function.BiConsumer<Integer, Integer> row) {
		int step = ROW + ROW_GAP;
		int bottom = top + windowHeight - GAP - 14;
		int perPage = Math.max(1, (bottom - listTop) / step);
		int count = Math.max(1, (size + perPage - 1) / perPage);
		listPage = Math.min(listPage, count - 1);
		for (int i = 0; i < perPage && listPage * perPage + i < size; i++) {
			row.accept(listPage * perPage + i, listTop + i * step);
		}
		if (count > 1) {
			addArrows(bottom, count);
		}
	}

	private void addArrows(int y, int count) {
		addRenderableWidget(GlassButton.tab(contentX, y, 24, 14, "<", () -> false, () -> {
			listPage = Math.floorMod(listPage - 1, count);
			rebuildWidgets();
		}));
		addRenderableWidget(GlassButton.tab(contentX + contentWidth - 24, y, 24, 14, ">", () -> false, () -> {
			listPage = Math.floorMod(listPage + 1, count);
			rebuildWidgets();
		}));
	}

	private void addPlaylistWidgets() {
		List<Library.Playlist> lists = Library.playlists();
		if (openPlaylist == null) {
			EditBox name = new EditBox(font, contentX, top + 28, contentWidth - 54, 16, Component.literal("Playlist name"));
			name.setMaxLength(40);
			name.setValue(newName);
			name.setResponder(value -> newName = value);
			addRenderableWidget(name);
			addRenderableWidget(GlassButton.tab(contentX + contentWidth - 50, top + 27, 50, 18, "Create",
					() -> false, () -> {
				String title = newName.isBlank() ? "Playlist " + (lists.size() + 1) : newName.strip();
				lists.add(new Library.Playlist(title));
				Library.save();
				newName = "";
				rebuildWidgets();
			}));
			addRows(top + 50, lists.size(), (i, y) -> {
				Library.Playlist list = lists.get(i);
				String songs = list.files.size() == 1 ? "1 song" : list.files.size() + " songs";
				addRenderableWidget(GlassButton.track(contentX, y, contentWidth, ROW, () -> list.name, () -> songs,
						() -> false, () -> {
					openPlaylist = list;
					addingSongs = false;
					confirmDelete = false;
					listPage = 0;
					rebuildWidgets();
				}));
			});
			return;
		}

		Library.Playlist list = openPlaylist;
		int w = (contentWidth - 6) / 3;
		addRenderableWidget(GlassButton.tab(contentX, top + 28, w, 18, "Back", () -> false, () -> {
			openPlaylist = null;
			listPage = 0;
			rebuildWidgets();
		}));
		addRenderableWidget(GlassButton.tab(contentX + w + 3, top + 28, w, 18, addingSongs ? "Done" : "Add Songs",
				() -> addingSongs, () -> {
			addingSongs = !addingSongs;
			listPage = 0;
			rebuildWidgets();
		}));
		addRenderableWidget(GlassButton.tab(contentX + (w + 3) * 2, top + 28, w, 18, confirmDelete ? "Sure?" : "Delete",
				() -> confirmDelete, () -> {
			if (confirmDelete) {
				lists.remove(list);
				Library.save();
				openPlaylist = null;
			}
			confirmDelete = !confirmDelete;
			rebuildWidgets();
		}));

		if (addingSongs) {
			addRows(top + 50, tracks.size(), (i, y) -> {
				Path track = tracks.get(i);
				String file = track.getFileName().toString();
				addRenderableWidget(GlassButton.track(contentX, y, contentWidth, ROW, () -> LocalPlayer.nameOf(track),
						() -> list.files.contains(file) ? "Added" : "+", () -> false, () -> {
					if (!list.files.remove(file)) {
						list.files.add(file);
					}
					Library.save();
				}));
			});
			return;
		}
		// Songs deleted from the folder are not shown.
		List<Path> songs = list.files.stream().map(LocalPlayer.musicFolder()::resolve).filter(tracks::contains).toList();
		addRows(top + 50, songs.size(), (i, y) -> {
			Path track = songs.get(i);
			addRenderableWidget(GlassButton.track(contentX, y, contentWidth, ROW, () -> LocalPlayer.nameOf(track),
					() -> formatOf(track), () -> track.equals(player.current()), () -> player.playFrom(list, track)));
		});
	}

	/** Help and changelog text, wrapped to the window and split into pages. */
	private List<String> textLines() {
		List<String> lines = new java.util.ArrayList<>();
		for (String paragraph : current == Page.HELP ? Texts.HELP : Texts.CHANGELOG) {
			lines.addAll(Glass.wrap(paragraph, contentWidth, false, 8));
		}
		return lines;
	}

	private int linesPerPage() {
		return Math.max(1, (windowHeight - 28 - GAP - 16) / 11);
	}

	private void addTextPager() {
		int count = Math.max(1, (textLines().size() + linesPerPage() - 1) / linesPerPage());
		listPage = Math.min(listPage, count - 1);
		if (count > 1) {
			addArrows(top + windowHeight - GAP - 14, count);
		}
	}

	private void renderText(GuiGraphics g) {
		List<String> lines = textLines();
		int perPage = linesPerPage();
		for (int i = 0; i < perPage && listPage * perPage + i < lines.size(); i++) {
			Glass.text(g, lines.get(listPage * perPage + i), contentX, top + 28 + i * 11, Glass.NAVY, false);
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
		if (Lyrics.revision() != lyricsRevision || Covers.revision() != coverRevision || !Objects.equals(lyricsTrack, player.current())) {
			rebuildWidgets();
		}
		if (++ticks % 40 == 0 && !LocalPlayer.tracks().equals(tracks)) {
			rebuildWidgets();
		}
	}

	/** No blur or tint: the world stays untouched outside the window, as the design asks. */
	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		int opacity = switch (Settings.get(Settings.Key.MENU_GLASS)) {
			case "Clear" -> 0xB4;
			default -> 0xFF;
		};
		Glass.shape(g, Glass.WINDOW, left, top, windowWidth, windowHeight, opacity << 24 | 0xFFFFFF);
		if (Settings.get(Settings.Key.MENU_GLASS).equals("Solid")) {
			// A second layer makes the glass thicker.
			Glass.shape(g, Glass.WINDOW, left, top, windowWidth, windowHeight);
		}
		Glass.shape(g, Glass.PANEL, cardX, cardTop, cardWidth, cardHeight);
		g.fill(left + sidebar, top + 10, left + sidebar + 1, top + windowHeight - 10, Glass.TRACK);

		Glass.text(g, "Sounecraft", left + 11, top + 10, Glass.NAVY, true);
		boolean covers = coverMode && player.current() != null;
		Glass.text(g, covers ? "Find Cover" : current.label, contentX, top + 10, Glass.NAVY, true);

		renderNowPlaying(g);
		if (covers) {
			String status = Covers.status(player.current());
			Glass.centered(g, status.isEmpty() && Covers.results(player.current()).isEmpty() ? "Search, then tap a cover" : status,
					contentX + contentWidth / 2, top + 47, contentWidth, Glass.SLATE, false);
			return;
		}
		switch (current) {
			case HOME -> renderHome(g);
			case LIBRARY -> renderLibrary(g);
			case LYRICS -> renderLyrics(g);
			case PLAYLISTS -> {
				if (openPlaylist != null) {
					Glass.centered(g, openPlaylist.name, contentX + contentWidth - 50, top + 10, 90, Glass.SLATE, false);
				} else if (Library.playlists().isEmpty()) {
					renderMessage(g, "No playlists yet", "Type a name, then tap Create");
				}
			}
			case HELP, CHANGELOG -> renderText(g);
			case SETTINGS -> {
				// Only the buttons added in init.
			}
			case ABOUT -> {
				renderMessage(g, "Sounecraft " + version(), "In-game music experience");
				Glass.centered(g, "Library: " + Library.engine(), contentX + contentWidth / 2,
						top + windowHeight / 2 + 18, contentWidth, Glass.SLATE, false);
			}
			default -> renderMessage(g, current.label, "Not available yet");
		}
	}

	private void renderNowPlaying(GuiGraphics g) {
		int center = cardX + cardWidth / 2;
		Glass.texture(g, CoverArt.texture(), center - artSize / 2, artY, artSize, artSize);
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
