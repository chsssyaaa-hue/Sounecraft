package dev.sounecraft;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Playlists, kept in a plain file. SQLite is not used: loading its native code closed the game on iOS.
 * Client thread only.
 */
final class Library {
	private static final Logger LOGGER = LoggerFactory.getLogger("sounecraft");
	private static final Gson GSON = new Gson();

	static final class Playlist {
		String name;
		List<String> files = new ArrayList<>();

		Playlist(String name) {
			this.name = name;
		}
	}

	private static List<Playlist> playlists;

	private Library() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getGameDir().resolve("Sounecraft").resolve("playlists.json");
	}

	static List<Playlist> playlists() {
		if (playlists == null) {
			playlists = new ArrayList<>();
			try {
				if (Files.isRegularFile(file())) {
					List<Playlist> stored = GSON.fromJson(Files.readString(file()), new TypeToken<List<Playlist>>() {
					}.getType());
					if (stored != null) {
						playlists.addAll(stored);
					}
				}
			} catch (IOException | RuntimeException e) {
				LOGGER.warn("Could not read playlists", e);
			}
		}
		return playlists;
	}

	/** Call after any change to the playlists. */
	static void save() {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), GSON.toJson(playlists()));
		} catch (IOException e) {
			LOGGER.warn("Could not save playlists", e);
		}
	}
}
