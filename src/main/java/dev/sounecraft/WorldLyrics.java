package dev.sounecraft;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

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

	private WorldLyrics() {
	}

	static void render(GuiGraphics g, LocalPlayer player) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer.Sung sung = Settings.on(Settings.Key.WORLD_LYRICS) && client.level != null ? player.sung() : null;
		// Changing a placement option lays the line out again.
		// A song without synced lyrics says so for its first seconds.
		boolean missing = sung == null && Settings.on(Settings.Key.WORLD_LYRICS) && client.level != null
				&& player.duration() > 0 && player.lyricLine() == null && player.position() < 6;
		String newKey = missing ? "missing " + player.current() : sung == null ? "" : sung.track() + "#" + sung.index() + Settings.get(Settings.Key.WORLD_SIZE)
				+ Settings.get(Settings.Key.WORLD_HEIGHT) + Settings.get(Settings.Key.WORLD_SHAPE);
		if (!newKey.equals(key)) {
			key = newKey;
			changedAt = System.nanoTime();
			fading = words;
			String text = missing ? "Lyrics Unavailable" : sung == null || sung.text().equals("\u266A") ? "" : sung.text();
			words = text.isEmpty() ? List.of()
					: layout(client.gameRenderer.getMainCamera(), text.toUpperCase(Locale.ROOT).split("\\s+"));
		}
		if (client.level == null) {
			words = fading = List.of();
			return;
		}

		boolean animate = Settings.on(Settings.Key.ANIMATION);
		float since = (System.nanoTime() - changedAt) / 1e9f;
		if (animate && since < FADE_OUT) {
			for (Word word : fading) {
				draw(g, client, word, 1 - since / FADE_OUT, 0);
			}
		}
		if (sung == null) {
			if (missing) {
				for (Word word : words) {
					draw(g, client, word, Math.min(1, since / 0.4f), 0);
				}
			}
			return;
		}
		for (int i = 0; i < words.size(); i++) {
			// The words pop in one after another at the start of the line.
			float shown = animate ? Math.max(0, Math.min(1, (sung.age() - i * 0.09f) / 0.22f)) : 1;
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
		double size = switch (Settings.get(Settings.Key.WORLD_SIZE)) {
			case "Small" -> DEGREES_PER_PIXEL * 0.7;
			case "Large" -> DEGREES_PER_PIXEL * 1.35;
			default -> DEGREES_PER_PIXEL;
		};
		double lift = switch (Settings.get(Settings.Key.WORLD_HEIGHT)) {
			case "Low" -> -10;
			case "High" -> 12;
			default -> 0;
		};
		double bend = Settings.get(Settings.Key.WORLD_SHAPE).equals("Flat") ? 0 : 1;
		for (String text : texts) {
			int width = Glass.width(text, true);
			if (!row.isEmpty() && (rowWidth + space + width) * size > MAX_ROW_DEGREES) {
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
		double elevation = Math.max(12, Math.min(38, 18 - camera.xRot())) + lift;
		List<Word> placed = new ArrayList<>();
		for (int r = 0; r < rows.size(); r++) {
			int total = -space;
			for (String text : rows.get(r)) {
				total += Glass.width(text, true) + space;
			}
			double x = -total / 2.0;
			for (String text : rows.get(r)) {
				int width = Glass.width(text, true);
				double from = x * size;
				double to = (x + width) * size;
				double middle = (from + to) / 2;
				double base = elevation - r * 14 * size;
				placed.add(new Word(text, width,
						point(eye, yaw + from, base - droop(from) * bend),
						point(eye, yaw + to, base - droop(to) * bend),
						point(eye, yaw + middle, base - droop(middle) * bend),
						point(eye, yaw + middle, base - droop(middle) * bend + size)));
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
		Glass.text(g, word.text(), -word.width() / 2, y, a << 24 | Glass.named(Settings.get(Settings.Key.WORLD_COLOR)) & 0xFFFFFF, true);
		g.pose().popMatrix();
	}

	private static Vec3 toScreen(GuiGraphics g, Minecraft client, Vec3 point) {
		Vec3 ndc = client.gameRenderer.projectPointToScreen(point);
		return new Vec3((ndc.x + 1) / 2 * g.guiWidth(), (1 - ndc.y) / 2 * g.guiHeight(), 0);
	}
}
