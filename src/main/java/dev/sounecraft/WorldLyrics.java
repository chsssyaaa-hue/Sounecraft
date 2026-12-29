package dev.sounecraft;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The sung line floating in the sky on an arc. Each line stays where it appeared in the world.
 * Words are projected to the screen and drawn on the HUD, so shaders cannot break them.
 */
final class WorldLyrics {
	private static final double DISTANCE = 12;
	/** Degrees of view covered by one font pixel, and the widest row. */
	private static final double DEGREES_PER_PIXEL = 0.32;
	private static final double MAX_ROW_DEGREES = 76;
	private static final float FADE_OUT = 0.6f;

	/** A word placed in the world: its two ends and a point one font pixel above its middle. */
	private record Word(String text, int width, Vec3 left, Vec3 right, Vec3 middle, Vec3 above) {
	}

	private static List<Word> words = List.of();
	private static List<Word> fading = List.of();
	private static String key = "";
	private static long changedAt;
	private static Boolean enabled;

	private WorldLyrics() {
	}

	private static Path offMarker() {
		return FabricLoader.getInstance().getGameDir().resolve("Sounecraft").resolve("world_lyrics_off");
	}

	static boolean enabled() {
		if (enabled == null) {
			enabled = !Files.exists(offMarker());
		}
		return enabled;
	}

	static void setEnabled(boolean value) {
		enabled = value;
		try {
			if (value) {
				Files.deleteIfExists(offMarker());
			} else {
				Files.createDirectories(offMarker().getParent());
				Files.writeString(offMarker(), "");
			}
		} catch (IOException e) {
			LoggerFactory.getLogger("sounecraft").warn("Could not save the World Lyrics setting", e);
		}
	}

	static void render(GuiGraphics g, LocalPlayer player) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer.Sung sung = enabled() && client.level != null ? player.sung() : null;
		String newKey = sung == null ? "" : sung.track() + "#" + sung.index();
		if (!newKey.equals(key)) {
			key = newKey;
			changedAt = System.nanoTime();
			fading = words;
			words = sung == null || sung.text().equals("\u266A") ? List.of()
					: layout(client.gameRenderer.getMainCamera(), sung.text().toUpperCase(Locale.ROOT).split("\\s+"));
		}
		if (client.level == null) {
			words = fading = List.of();
			return;
		}

		float since = (System.nanoTime() - changedAt) / 1e9f;
		if (since < FADE_OUT) {
			for (Word word : fading) {
				draw(g, client, word, 1 - since / FADE_OUT, 0);
			}
		}
		if (sung == null) {
			return;
		}
		for (int i = 0; i < words.size(); i++) {
			// The words pop in one after another at the start of the line.
			float shown = Math.max(0, Math.min(1, (sung.age() - i * 0.09f) / 0.22f));
			if (shown > 0) {
				draw(g, client, words.get(i), shown, (1 - shown) * 7);
			}
		}
	}

	/** Splits the words into rows and places them on an arc in front of the camera. */
	private static List<Word> layout(Camera camera, String[] texts) {
		List<List<String>> rows = new ArrayList<>();
		List<String> row = new ArrayList<>();
		int rowWidth = 0;
		int space = 9;
		for (String text : texts) {
			int width = Glass.width(text, true);
			if (!row.isEmpty() && (rowWidth + space + width) * DEGREES_PER_PIXEL > MAX_ROW_DEGREES) {
				rows.add(row);
				row = new ArrayList<>();
				rowWidth = 0;
			}
			rowWidth += (row.isEmpty() ? 0 : space) + width;
			row.add(text);
		}
		rows.add(row);

		Vec3 eye = camera.position();
		double yaw = camera.yRot();
		// Above the horizon, following the view only within the sky.
		double elevation = Math.max(12, Math.min(38, 18 - camera.xRot()));
		List<Word> placed = new ArrayList<>();
		for (int r = 0; r < rows.size(); r++) {
			int total = -space;
			for (String text : rows.get(r)) {
				total += Glass.width(text, true) + space;
			}
			double x = -total / 2.0;
			for (String text : rows.get(r)) {
				int width = Glass.width(text, true);
				double from = x * DEGREES_PER_PIXEL;
				double to = (x + width) * DEGREES_PER_PIXEL;
				double middle = (from + to) / 2;
				double base = elevation - r * 14 * DEGREES_PER_PIXEL;
				placed.add(new Word(text, width,
						point(eye, yaw + from, base - droop(from)),
						point(eye, yaw + to, base - droop(to)),
						point(eye, yaw + middle, base - droop(middle)),
						point(eye, yaw + middle, base - droop(middle) + DEGREES_PER_PIXEL)));
				x += width + space;
			}
		}
		return placed;
	}

	/** Bends the rows down toward their ends. */
	private static double droop(double degreesFromCentre) {
		double part = degreesFromCentre / (MAX_ROW_DEGREES / 2);
		return part * part * 6;
	}

	private static Vec3 point(Vec3 eye, double yaw, double elevation) {
		return eye.add(Vec3.directionFromRotation((float) -elevation, (float) yaw).scale(DISTANCE));
	}

	private static void draw(GuiGraphics g, Minecraft client, Word word, float alpha, float rise) {
		Camera camera = client.gameRenderer.getMainCamera();
		Vec3 forward = Vec3.directionFromRotation(camera.xRot(), camera.yRot());
		// Points beside or behind the camera project to nonsense.
		if (word.middle().subtract(camera.position()).normalize().dot(forward) < 0.35) {
			return;
		}
		Vec3 middle = toScreen(g, client, word.middle());
		Vec3 above = toScreen(g, client, word.above());
		Vec3 left = toScreen(g, client, word.left());
		Vec3 right = toScreen(g, client, word.right());
		float scale = (float) Math.hypot(above.x - middle.x, above.y - middle.y);
		float angle = (float) Math.atan2(right.y - left.y, right.x - left.x);

		g.pose().pushMatrix();
		g.pose().translate((float) middle.x, (float) middle.y);
		g.pose().rotate(angle);
		g.pose().scale(scale, scale);
		int a = Math.max(8, Math.round(alpha * 255));
		int y = Math.round(-4 + rise);
		Glass.text(g, word.text(), -word.width() / 2 + 1, y + 1, (a / 2) << 24, true);
		Glass.text(g, word.text(), -word.width() / 2, y, a << 24 | 0xFFFFFF, true);
		g.pose().popMatrix();
	}

	private static Vec3 toScreen(GuiGraphics g, Minecraft client, Vec3 point) {
		Vec3 ndc = client.gameRenderer.projectPointToScreen(point);
		return new Vec3((ndc.x + 1) / 2 * g.guiWidth(), (1 - ndc.y) / 2 * g.guiHeight(), 0);
	}
}
