package dev.sounecraft;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Searching LRCLIB and remembering which result the player picked for each audio file.
 * Nothing is ever picked automatically. All methods run on the client thread.
 */
final class Lyrics {
	private static final Logger LOGGER = LoggerFactory.getLogger("sounecraft");
	private static final Gson GSON = new Gson();

	record Result(String title, String artist, float duration, String synced, String plain) {
	}

	/** The player's choice for one audio file. */
	static final class Choice {
		String title;
		String artist;
		String synced;
		String plain;
		float offset;
		private transient List<LyricsText.Line> lines;

		List<LyricsText.Line> lines() {
			if (lines == null) {
				lines = synced == null ? List.of() : LyricsText.parse(synced);
			}
			return lines;
		}
	}

	private static final Map<Path, Choice> CHOICES = new HashMap<>();
	private static HttpClient http;
	private static int generation;
	private static int revision;
	private static Path searchedFor;
	private static List<Result> results = List.of();
	private static String status = "";

	private Lyrics() {
	}

	/** Changes whenever the screen needs to be rebuilt. */
	static int revision() {
		return revision;
	}

	static List<Result> results(Path track) {
		return track != null && track.equals(searchedFor) ? results : List.of();
	}

	static String status(Path track) {
		return track != null && track.equals(searchedFor) ? status : "";
	}

	/** The saved choice for this file, or null. */
	static Choice choice(Path track) {
		if (track == null) {
			return null;
		}
		if (!CHOICES.containsKey(track)) {
			CHOICES.put(track, read(track));
		}
		return CHOICES.get(track);
	}

	static void search(Path track, String query) {
		if (query.isBlank()) {
			return;
		}
		int mine = ++generation;
		searchedFor = track;
		results = List.of();
		status = "Searching...";
		revision++;

		if (http == null) {
			http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
		}
		HttpRequest request = HttpRequest.newBuilder(URI.create(
						"https://lrclib.net/api/search?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8)))
				.header("User-Agent", "Sounecraft (https://github.com/chsssyaaa-hue/Sounecraft)")
				.timeout(Duration.ofSeconds(20))
				.build();
		http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
				.thenApply(response -> {
					if (response.statusCode() != 200) {
						throw new IllegalStateException("HTTP " + response.statusCode());
					}
					return parseResults(response.body());
				})
				.whenComplete((found, error) -> Minecraft.getInstance().execute(() -> {
					if (mine != generation) {
						return;
					}
					if (error != null) {
						LOGGER.warn("Lyrics search failed", error);
						status = "Search failed. Try again.";
					} else {
						results = found;
						status = found.isEmpty() ? "No results" : "";
					}
					revision++;
				}));
	}

	private static List<Result> parseResults(String body) {
		JsonArray array = JsonParser.parseString(body).getAsJsonArray();
		List<Result> found = new ArrayList<>();
		for (JsonElement element : array) {
			JsonObject item = element.getAsJsonObject();
			String synced = text(item, "syncedLyrics");
			String plain = text(item, "plainLyrics");
			if (synced == null && plain == null) {
				continue;
			}
			JsonElement duration = item.get("duration");
			found.add(new Result(text(item, "trackName"), text(item, "artistName"),
					duration == null || duration.isJsonNull() ? 0 : duration.getAsFloat(), synced, plain));
		}
		// Synced results first; the order within each group stays as LRCLIB sent it.
		found.sort(Comparator.comparing((Result result) -> result.synced() == null));
		return found.size() > 30 ? List.copyOf(found.subList(0, 30)) : found;
	}

	private static String text(JsonObject item, String key) {
		JsonElement value = item.get(key);
		return value == null || value.isJsonNull() || value.getAsString().isBlank() ? null : value.getAsString();
	}

	static void choose(Path track, Result result) {
		Choice choice = new Choice();
		choice.title = result.title();
		choice.artist = result.artist();
		choice.synced = result.synced();
		choice.plain = result.plain();
		CHOICES.put(track, choice);
		write(track, choice);
		revision++;
	}

	static void remove(Path track) {
		CHOICES.put(track, null);
		try {
			Files.deleteIfExists(fileFor(track));
		} catch (IOException e) {
			LOGGER.warn("Could not remove lyrics for {}", track, e);
		}
		revision++;
	}

	/** Positive values show the lyrics later, negative earlier. */
	static void shift(Path track, float seconds) {
		Choice choice = choice(track);
		if (choice != null) {
			choice.offset += seconds;
			write(track, choice);
		}
	}

	private static Path fileFor(Path track) {
		return FabricLoader.getInstance().getGameDir().resolve("Sounecraft").resolve("Lyrics")
				.resolve(track.getFileName().toString() + ".json");
	}

	private static Choice read(Path track) {
		Path file = fileFor(track);
		if (!Files.isRegularFile(file)) {
			return null;
		}
		try {
			return GSON.fromJson(Files.readString(file), Choice.class);
		} catch (IOException | JsonParseException e) {
			LOGGER.warn("Ignoring unreadable lyrics file {}", file, e);
			return null;
		}
	}

	private static void write(Path track, Choice choice) {
		Path file = fileFor(track);
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, GSON.toJson(choice));
		} catch (IOException e) {
			LOGGER.warn("Could not save lyrics to {}", file, e);
		}
	}
}
