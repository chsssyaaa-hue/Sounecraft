package dev.sounecraft;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The song card and the sung line floating in the sky. Each stays where it appeared in the world.
 * Everything is projected to the screen and drawn on the HUD, so shaders cannot break it.
 */
final class WorldLyrics {
	private static final double DISTANCE = 12;
	/** Degrees of view covered by one font pixel, and the widest row. */
	private static final double DEGREES_PER_PIXEL = 0.32;
	private static final double MAX_ROW_DEGREES = 72;
	private static final int MAX_ROW_WORDS = 4;
	private static final int SPACE = 13;
	private static final int ROW_HEIGHT = 18;
	private static final float FADE_OUT = 0.45f;
	private static final int CARD_WIDTH = 132;
	private static final int CARD_HEIGHT = 42;

	/** A spot in the world with a point one font pixel to the right and one above. */
	private record Anchor(Vec3 middle, Vec3 right, Vec3 above) {
	}

	private record Word(String text, Anchor anchor) {
	}

	/** The sky plane in front of the camera at the moment something appeared. */
	private record Sky(Vec3 eye, Vec3 forward, Vec3 side, Vec3 up) {
		static Sky facing(Camera camera, double lift) {
			double yaw = camera.yRot();
			// Above the horizon, following the view only within the sky.
			double elevation = Math.max(12, Math.min(34, 18 - camera.xRot())) + lift;
			Vec3 forward = Vec3.directionFromRotation((float) -elevation, (float) yaw);
			Vec3 side = Vec3.directionFromRotation(0, (float) yaw + 90);
			return new Sky(camera.position(), forward, side, side.cross(forward));
		}

		/** Degrees right of and above the centre. Angles stay true however high the sky is looked at. */
		Vec3 point(double across, double height) {
			double a = Math.toRadians(across);
			Vec3 way = forward.scale(Math.cos(a)).add(side.scale(Math.sin(a))).add(up.scale(Math.tan(Math.toRadians(height))));
			return eye.add(way.normalize().scale(DISTANCE));
		}

		Anchor anchor(double across, double height, double pixel) {
			return new Anchor(point(across, height), point(across + pixel, height), point(across, height + pixel));
		}
	}

	private static List<Word> words = List.of();
	private static List<Word> fading = List.of();
	private static String key = "";
	private static long changedAt;

	private static Anchor card;
	private static int cardPlay = -1;
	private static long cardAt;
	private static float cardSeconds;

	private WorldLyrics() {
	}

	static void render(GuiGraphics g, LocalPlayer player) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			words = fading = List.of();
			card = null;
			key = "";
			return;
		}
		Camera camera = client.gameRenderer.getMainCamera();
		if (renderCard(g, client, camera, player)) {
			words = fading = List.of();
			key = "";
			return;
		}

		boolean on = Settings.on(Settings.Key.WORLD_LYRICS);
		LocalPlayer.Sung sung = on ? player.sung() : null;
		// A song without synced lyrics says so for a few seconds after its card.
		float position = player.position();
		float from = player.plays() == cardPlay ? cardSeconds : 0;
		boolean missing = on && sung == null && player.duration() > 0 && player.lyricLine() == null
				&& position < from + 5;
		// Changing a placement option lays the line out again.
		String newKey = missing ? "missing " + player.plays() : sung == null ? "" : sung.track() + "#" + sung.index()
				+ Settings.get(Settings.Key.WORLD_SIZE) + Settings.get(Settings.Key.WORLD_HEIGHT)
				+ Settings.get(Settings.Key.WORLD_SHAPE);
		if (!newKey.equals(key)) {
			key = newKey;
			changedAt = System.nanoTime();
			fading = words;
			String text = missing ? "Lyrics Unavailable" : sung == null || sung.text().equals("\u266A") ? "" : sung.text();
			words = text.isEmpty() ? List.of() : layout(camera, text.toUpperCase(Locale.ROOT).strip().split("\\s+"));
		}

		boolean animate = Settings.on(Settings.Key.ANIMATION);
		float since = (System.nanoTime() - changedAt) / 1e9f;
		if (animate && since < FADE_OUT) {
			float left = 1 - since / FADE_OUT;
			for (Word word : fading) {
				draw(g, client, word, left * left, -(1 - left) * 5);
			}
		}
		// Timed by this screen's own clock, so the motion stays smooth between audio updates.
		for (int i = 0; i < words.size(); i++) {
			float t = animate ? Math.max(0, Math.min(1, (since - i * 0.06f) / 0.35f)) : 1;
			if (t > 0) {
				float eased = 1 - (1 - t) * (1 - t) * (1 - t);
				draw(g, client, words.get(i), eased, (1 - eased) * 6);
			}
		}
	}

	/** The card shown when a song starts. True while it is up, and lyrics wait for it. */
	private static boolean renderCard(GuiGraphics g, Minecraft client, Camera camera, LocalPlayer player) {
		if (!Settings.on(Settings.Key.SONG_CARD) || player.duration() <= 0) {
			return false;
		}
		// Appears the first time the sky is in view, not behind a menu.
		if (player.plays() != cardPlay && client.screen == null) {
			cardPlay = player.plays();
			card = null;
			cardSeconds = 0;
			if (player.position() < 15) {
				card = Sky.facing(camera, 0).anchor(0, 0, DEGREES_PER_PIXEL);
				cardAt = System.nanoTime();
				// Gone by the first sung line when the intro is long enough.
				float first = player.firstLyricTime() - player.position();
				cardSeconds = first < 0 ? 5 : Math.max(2.8f, Math.min(6, first - 0.2f));
			}
		}
		if (card == null || player.plays() != cardPlay) {
			return false;
		}
		float age = (System.nanoTime() - cardAt) / 1e9f;
		if (age > cardSeconds) {
			card = null;
			return false;
		}
		float in = Math.min(1, age / 0.5f);
		float out = Math.min(1, (cardSeconds - age) / 0.4f);
		// Overshoots a little on the way in.
		float grow = in - 1;
		float size = 0.55f + 0.45f * (1 + 2.7f * grow * grow * grow + 1.7f * grow * grow);
		float alpha = Math.min(in * 2, out);
		if (alpha <= 0 || !place(g, client, card, size, (1 - out) * -10)) {
			return true;
		}
		int a = Math.round(Math.min(1, alpha) * 255);
		int left = -CARD_WIDTH / 2;
		int top = -CARD_HEIGHT / 2;
		Glass.shape(g, Glass.WORD, left - 1, top - 1, CARD_WIDTH + 2, CARD_HEIGHT + 2,
				a << 24 | Glass.accent() & 0xFFFFFF);
		Glass.shape(g, Glass.WORD, left, top, CARD_WIDTH, CARD_HEIGHT, a * 235 / 255 << 24 | 0x0B1220);
		Glass.tinted(g, CoverArt.texture(), left + 5, top + 5, 32, 32, a << 24 | 0xFFFFFF);
		int textX = left + 43;
		int room = CARD_WIDTH - 49;
		if (a > 8) {
			Glass.text(g, Glass.fit(player.songTitle(), room, true), textX, top + 11, a << 24 | 0xFFFFFF, true);
			Glass.text(g, Glass.fit(player.songArtist(), room, false), textX, top + 24, a << 24 | 0xB8C2D4, false);
		}
		g.pose().popMatrix();
		return true;
	}

	/** Splits the words into rows and places them on an arc in front of the camera. */
	private static List<Word> layout(Camera camera, String[] texts) {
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

		List<List<String>> rows = new ArrayList<>();
		List<String> row = new ArrayList<>();
		int rowWidth = 0;
		for (String text : texts) {
			int width = Glass.displayWidth(text);
			if (!row.isEmpty() && (row.size() == MAX_ROW_WORDS || (rowWidth + SPACE + width) * size > MAX_ROW_DEGREES)) {
				rows.add(row);
				row = new ArrayList<>();
				rowWidth = 0;
			}
			rowWidth += (row.isEmpty() ? 0 : SPACE) + width;
			row.add(text);
		}
		rows.add(row);

		Sky sky = Sky.facing(camera, lift);
		List<Word> placed = new ArrayList<>();
		for (int r = 0; r < rows.size(); r++) {
			int total = -SPACE;
			for (String text : rows.get(r)) {
				total += Glass.displayWidth(text) + SPACE;
			}
			double x = -total / 2.0;
			for (String text : rows.get(r)) {
				int width = Glass.displayWidth(text);
				double across = (x + width / 2.0) * size;
				double part = across / (MAX_ROW_DEGREES / 2);
				double height = ((rows.size() - 1) / 2.0 - r) * ROW_HEIGHT * size - part * part * 3 * bend;
				placed.add(new Word(text, sky.anchor(across, height, size)));
				x += width + SPACE;
			}
		}
		return placed;
	}

	/** Moves the drawing origin to a spot in the sky. False, and nothing pushed, when it is out of view. */
	private static boolean place(GuiGraphics g, Minecraft client, Anchor anchor, float size, float rise) {
		Camera camera = client.gameRenderer.getMainCamera();
		Vec3 forward = Vec3.directionFromRotation(camera.xRot(), camera.yRot());
		// Points beside or behind the camera project to nonsense.
		if (anchor.middle().subtract(camera.position()).normalize().dot(forward) < 0.35) {
			return false;
		}
		Vec3 middle = toScreen(g, client, anchor.middle());
		Vec3 right = toScreen(g, client, anchor.right());
		Vec3 above = toScreen(g, client, anchor.above());
		float scale = (float) Math.hypot(above.x - middle.x, above.y - middle.y) * size;
		float angle = (float) Math.atan2(right.y - middle.y, right.x - middle.x);
		g.pose().pushMatrix();
		g.pose().translate((float) middle.x, (float) middle.y);
		g.pose().rotate(angle);
		g.pose().scale(scale, scale);
		// Kept as a fraction: rounding here would make the motion step.
		g.pose().translate(0, rise);
		return true;
	}

	private static void draw(GuiGraphics g, Minecraft client, Word word, float alpha, float rise) {
		int a = Math.round(alpha * 255);
		if (a < 8 || !place(g, client, word.anchor(), 1, rise)) {
			return;
		}
		int accent = Glass.accent() & 0xFFFFFF;
		int chosen = Glass.named(Settings.get(Settings.Key.WORLD_COLOR)) & 0xFFFFFF;
		if (CoverArt.accent() != 0) {
			// Mostly white, tinted toward the cover.
			chosen = blend(0xFFFFFF, accent, 0.3f);
		}
		g.pose().translate(-Glass.displayWidth(word.text()) / 2f, -5);
		int glow = a / 5;
		if (glow >= 8) {
			float[][] around = {{-0.8f, 0}, {0.8f, 0}, {0, -0.8f}, {0, 0.8f}};
			for (float[] offset : around) {
				g.pose().pushMatrix();
				g.pose().translate(offset[0], offset[1]);
				Glass.display(g, word.text(), glow << 24 | accent);
				g.pose().popMatrix();
			}
		}
		Glass.display(g, word.text(), a << 24 | chosen);
		g.pose().popMatrix();
	}

	private static int blend(int from, int to, float amount) {
		int result = 0;
		for (int shift = 0; shift <= 16; shift += 8) {
			int a = from >> shift & 0xFF;
			int b = to >> shift & 0xFF;
			result |= Math.round(a + (b - a) * amount) << shift;
		}
		return result;
	}

	private static Vec3 toScreen(GuiGraphics g, Minecraft client, Vec3 point) {
		Vec3 ndc = client.gameRenderer.projectPointToScreen(point);
		return new Vec3((ndc.x + 1) / 2 * g.guiWidth(), (1 - ndc.y) / 2 * g.guiHeight(), 0);
	}
}
