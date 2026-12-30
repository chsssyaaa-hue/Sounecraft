package dev.sounecraft;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/** Options for existing features, saved in Sounecraft/settings.properties. */
final class Settings {
	/** Each option cycles through its values; On/Off ones are shown as switches. */
	enum Key {
		VOLUME("Volume", "100"),
		AUTO_NEXT("Auto Next", "On", "On", "Off"),
		SHUFFLE("Shuffle", "Off", "On", "Off"),
		REPEAT("Repeat", "All", "All", "One", "Off"),
		PAUSE_WITH_GAME("Pause With Game", "Off", "On", "Off"),
		COVER_ART("Cover Art", "On", "On", "Off"),
		MENU_SIZE("Menu Size", "Normal", "Small", "Normal", "Large"),
		MENU_GLASS("Menu Opacity", "Normal", "Clear", "Normal", "Solid"),
		ISLAND_LYRICS("Island Lyrics", "On", "On", "Off"),
		HIGHLIGHT("Island Highlight", "Word", "Word", "Line"),
		ISLAND_COLOR("Highlight Color", "Blue", "Blue", "Purple", "Pink", "Green"),
		EQUALIZER("Equalizer Bars", "On", "On", "Off"),
		CONCERT("Concert Mode", "On", "On", "Off"),
		CONCERT_POWER("Concert Effects", "Normal", "Low", "Normal", "High"),
		SONG_CARD("Song Card", "On", "On", "Off"),
		COVER_COLOR("Cover Colors", "On", "On", "Off"),
		ANIMATION("Lyric Animation", "On", "On", "Off"),
		WORLD_LYRICS("World Lyrics", "On", "On", "Off"),
		WORLD_COLOR("World Lyrics Color", "White", "White", "Blue", "Purple", "Pink", "Yellow"),
		WORLD_SIZE("World Lyrics Size", "Normal", "Small", "Normal", "Large"),
		WORLD_HEIGHT("World Lyrics Height", "Normal", "Low", "Normal", "High"),
		WORLD_SHAPE("World Lyrics Shape", "Arc", "Arc", "Flat");

		final String label;
		final String standard;
		final List<String> values;

		Key(String label, String standard, String... values) {
			this.label = label;
			this.standard = standard;
			this.values = List.of(values);
		}

		private String id() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	private static Properties stored;

	private Settings() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getGameDir().resolve("Sounecraft").resolve("settings.properties");
	}

	private static Properties stored() {
		if (stored == null) {
			stored = new Properties();
			// The earlier build saved "World Lyrics off" as a marker file.
			if (Files.exists(file().resolveSibling("world_lyrics_off"))) {
				stored.setProperty(Key.WORLD_LYRICS.id(), "Off");
			}
			if (Files.exists(file())) {
				try (Reader reader = Files.newBufferedReader(file())) {
					stored.load(reader);
				} catch (IOException | IllegalArgumentException e) {
					LoggerFactory.getLogger("sounecraft").warn("Could not read settings", e);
				}
			}
		}
		return stored;
	}

	static String get(Key key) {
		String value = stored().getProperty(key.id(), key.standard);
		return key.values.contains(value) ? value : key.standard;
	}

	static boolean on(Key key) {
		return get(key).equals("On");
	}

	static boolean isSwitch(Key key) {
		return key.values.equals(List.of("On", "Off"));
	}

	static void next(Key key) {
		stored().setProperty(key.id(), key.values.get((key.values.indexOf(get(key)) + 1) % key.values.size()));
		save();
	}

	/** 0 to 100. */
	static int volume() {
		try {
			// The previous build stored values such as "75%".
			String value = stored().getProperty(Key.VOLUME.id(), Key.VOLUME.standard).replace("%", "");
			return Math.max(0, Math.min(100, Integer.parseInt(value.strip())));
		} catch (NumberFormatException e) {
			return 100;
		}
	}

	/** Takes effect at once; call save() when the slider is let go. */
	static void setVolume(int percent) {
		stored().setProperty(Key.VOLUME.id(), Integer.toString(Math.max(0, Math.min(100, percent))));
	}

	static void save() {
		try {
			Files.createDirectories(file().getParent());
			try (Writer writer = Files.newBufferedWriter(file())) {
				stored().store(writer, "Sounecraft");
			}
		} catch (IOException e) {
			LoggerFactory.getLogger("sounecraft").warn("Could not save settings", e);
		}
	}
}
