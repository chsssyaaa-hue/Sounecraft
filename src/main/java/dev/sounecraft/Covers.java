package dev.sounecraft;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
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
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Cover search through the iTunes Search API. Like lyrics, nothing is picked automatically.
 * All methods run on the client thread.
 */
final class Covers {
	private static final Logger LOGGER = LoggerFactory.getLogger("sounecraft");
	private static final int LIMIT = 12;

	record Result(String title, String artist, String imageUrl, Identifier preview) {
	}

	private record Found(String title, String artist, String imageUrl, int[] pixels) {
	}

	private static HttpClient http;
	private static int generation;
	private static int revision;
	private static Path searchedFor;
	private static List<Result> results = List.of();
	private static String status = "";

	private Covers() {
	}

	static int revision() {
		return revision;
	}

	static List<Result> results(Path track) {
		return track != null && track.equals(searchedFor) ? results : List.of();
	}

	static String status(Path track) {
		return track != null && track.equals(searchedFor) ? status : "";
	}

	/** Where the chosen cover of a song is kept, apart from the player's own files. */
	static Path fileFor(Path track) {
		return FabricLoader.getInstance().getGameDir().resolve("Sounecraft").resolve("Covers")
				.resolve(track.getFileName().toString() + ".img");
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

		String url = "https://itunes.apple.com/search?media=music&entity=song&limit=" + LIMIT + "&term="
				+ URLEncoder.encode(query, StandardCharsets.UTF_8);
		download(url).thenApplyAsync(Covers::withPreviews)
				.whenComplete((found, error) -> Minecraft.getInstance().execute(() -> {
					if (mine != generation) {
						return;
					}
					if (error != null) {
						LOGGER.warn("Cover search failed", error);
						status = "Search failed. Try again.";
					} else {
						List<Result> list = new ArrayList<>();
						for (Found item : found) {
							Identifier preview = Identifier.fromNamespaceAndPath("sounecraft", "preview/" + list.size());
							CoverArt.register(preview, item.pixels());
							list.add(new Result(item.title(), item.artist(), item.imageUrl(), preview));
						}
						results = list;
						status = list.isEmpty() ? "No results" : "";
					}
					revision++;
				}));
	}

	/** Downloads the full picture, saves it and shows it if that song is still the current one. */
	static void choose(Path track, Result result, LocalPlayer player) {
		status = "Saving...";
		revision++;
		download(result.imageUrl()).thenApplyAsync(image -> {
			int[] pixels = CoverArt.decode(image);
			if (pixels == null) {
				throw new IllegalStateException("Not a readable picture");
			}
			try {
				Files.createDirectories(fileFor(track).getParent());
				Files.write(fileFor(track), image);
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
			return pixels;
		}).whenComplete((pixels, error) -> Minecraft.getInstance().execute(() -> {
			if (error != null) {
				LOGGER.warn("Could not save the cover", error);
				status = "Could not save. Try again.";
			} else {
				status = "Cover saved";
				if (track.equals(player.current())) {
					CoverArt.use(pixels);
				}
			}
			revision++;
		}));
	}

	private static CompletableFuture<byte[]> download(String url) {
		if (http == null) {
			http = HttpClient.newBuilder()
					.connectTimeout(Duration.ofSeconds(10))
					.followRedirects(HttpClient.Redirect.NORMAL)
					.build();
		}
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
				.header("User-Agent", "Sounecraft (https://github.com/chsssyaaa-hue/Sounecraft)")
				.timeout(Duration.ofSeconds(20))
				.build();
		return http.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray()).thenApply(response -> {
			if (response.statusCode() != 200) {
				throw new IllegalStateException("HTTP " + response.statusCode());
			}
			return response.body();
		});
	}

	/** Background work: reads the result list and fetches the small pictures. */
	private static List<Found> withPreviews(byte[] body) {
		JsonObject json = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
		List<CompletableFuture<Found>> pending = new ArrayList<>();
		for (JsonElement element : json.getAsJsonArray("results")) {
			JsonObject item = element.getAsJsonObject();
			if (!item.has("artworkUrl100")) {
				continue;
			}
			String small = item.get("artworkUrl100").getAsString();
			String title = text(item, "trackName");
			String artist = text(item, "artistName");
			// The same address serves other sizes.
			String large = small.replace("100x100bb", "600x600bb");
			pending.add(download(small)
					.thenApply(image -> new Found(title, artist, large, CoverArt.decode(image)))
					.exceptionally(error -> null));
		}
		return pending.stream()
				.map(CompletableFuture::join)
				.filter(found -> found != null && found.pixels() != null)
				.toList();
	}

	private static String text(JsonObject item, String key) {
		return item.has(key) ? item.get(key).getAsString() : "";
	}
}
