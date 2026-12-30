package dev.sounecraft;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * The song library and playlists, kept in SQLite. Some devices cannot load SQLite's native code;
 * playlists then go to a plain file so they still work. Client thread only.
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
	private static Connection database;
	private static List<Path> synced;

	private Library() {
	}

	private static Path folder() {
		return FabricLoader.getInstance().getGameDir().resolve("Sounecraft");
	}

	static String engine() {
		playlists();
		return database != null ? "SQLite" : "File (SQLite not supported here)";
	}

	static List<Playlist> playlists() {
		if (playlists == null) {
			open();
			playlists = load();
		}
		return playlists;
	}

	private static void open() {
		try {
			Files.createDirectories(folder());
			// The driver is used directly because DriverManager does not see bundled libraries.
			database = new org.sqlite.JDBC().connect("jdbc:sqlite:" + folder().resolve("library.db"), new Properties());
			try (Statement statement = database.createStatement()) {
				statement.executeUpdate("CREATE TABLE IF NOT EXISTS track (file TEXT PRIMARY KEY, title TEXT, artist TEXT, size INTEGER)");
				statement.executeUpdate("CREATE TABLE IF NOT EXISTS playlist (position INTEGER PRIMARY KEY, name TEXT)");
				statement.executeUpdate("CREATE TABLE IF NOT EXISTS playlist_track (playlist INTEGER, position INTEGER, file TEXT)");
			}
		} catch (Throwable e) {
			// Throwable: a missing native library surfaces as an Error.
			LOGGER.warn("SQLite is not available, using a file instead", e);
			database = null;
		}
	}

	private static List<Playlist> load() {
		List<Playlist> found = new ArrayList<>();
		try {
			if (database != null) {
				try (Statement statement = database.createStatement();
						ResultSet rows = statement.executeQuery("SELECT position, name FROM playlist ORDER BY position")) {
					while (rows.next()) {
						Playlist playlist = new Playlist(rows.getString(2));
						try (PreparedStatement query = database.prepareStatement(
								"SELECT file FROM playlist_track WHERE playlist = ? ORDER BY position")) {
							query.setInt(1, rows.getInt(1));
							try (ResultSet files = query.executeQuery()) {
								while (files.next()) {
									playlist.files.add(files.getString(1));
								}
							}
						}
						found.add(playlist);
					}
				}
			} else if (Files.isRegularFile(folder().resolve("playlists.json"))) {
				List<Playlist> stored = GSON.fromJson(Files.readString(folder().resolve("playlists.json")),
						new TypeToken<List<Playlist>>() {
						}.getType());
				if (stored != null) {
					found.addAll(stored);
				}
			}
		} catch (SQLException | IOException | RuntimeException e) {
			LOGGER.warn("Could not read playlists", e);
		}
		return found;
	}

	/** Call after any change to the playlists. */
	static void save() {
		try {
			if (database == null) {
				Files.createDirectories(folder());
				Files.writeString(folder().resolve("playlists.json"), GSON.toJson(playlists()));
				return;
			}
			database.setAutoCommit(false);
			try (Statement statement = database.createStatement();
					PreparedStatement list = database.prepareStatement("INSERT INTO playlist VALUES (?, ?)");
					PreparedStatement entry = database.prepareStatement("INSERT INTO playlist_track VALUES (?, ?, ?)")) {
				statement.executeUpdate("DELETE FROM playlist");
				statement.executeUpdate("DELETE FROM playlist_track");
				for (int i = 0; i < playlists.size(); i++) {
					list.setInt(1, i);
					list.setString(2, playlists.get(i).name);
					list.executeUpdate();
					for (int j = 0; j < playlists.get(i).files.size(); j++) {
						entry.setInt(1, i);
						entry.setInt(2, j);
						entry.setString(3, playlists.get(i).files.get(j));
						entry.executeUpdate();
					}
				}
				database.commit();
			} catch (SQLException e) {
				database.rollback();
				throw e;
			} finally {
				database.setAutoCommit(true);
			}
		} catch (SQLException | IOException e) {
			LOGGER.warn("Could not save playlists", e);
		}
	}

	/** Makes the track table match the music folder. */
	static void sync(List<Path> tracks) {
		playlists();
		if (database == null || tracks.equals(synced)) {
			return;
		}
		try {
			database.setAutoCommit(false);
			try (Statement statement = database.createStatement();
					PreparedStatement insert = database.prepareStatement("INSERT INTO track VALUES (?, ?, ?, ?)")) {
				statement.executeUpdate("DELETE FROM track");
				for (Path track : tracks) {
					String name = LocalPlayer.nameOf(track);
					int split = name.indexOf(" - ");
					insert.setString(1, track.getFileName().toString());
					insert.setString(2, split < 0 ? name : name.substring(split + 3).strip());
					insert.setString(3, split < 0 ? null : name.substring(0, split).strip());
					insert.setLong(4, track.toFile().length());
					insert.executeUpdate();
				}
				database.commit();
				synced = tracks;
			} finally {
				database.setAutoCommit(true);
			}
		} catch (SQLException e) {
			LOGGER.warn("Could not update the library", e);
		}
	}
}
