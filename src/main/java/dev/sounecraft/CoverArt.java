package dev.sounecraft;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/** The current song's cover as a small square texture with rounded corners. */
final class CoverArt {
	private static final int SIZE = 128;
	private static final int RADIUS = 18;
	private static final Identifier ID = Identifier.fromNamespaceAndPath("sounecraft", "cover");
	private static boolean loaded;
	private static int accent;

	private CoverArt() {
	}

	/**
	 * Background work: ARGB pixels of the cover, or null. A cover chosen in the game comes first,
	 * then the picture inside the file, then a picture file named like the song.
	 */
	static int[] read(Path song, byte[] bytes) {
		byte[] image = readFile(Covers.fileFor(song));
		if (image == null) {
			image = CoverData.find(bytes);
		}
		for (String type : new String[]{".jpg", ".jpeg", ".png", ".JPG", ".JPEG", ".PNG"}) {
			if (image == null) {
				image = readFile(song.resolveSibling(LocalPlayer.nameOf(song) + type));
			}
		}
		return image == null ? null : decode(image);
	}

	private static byte[] readFile(Path file) {
		try {
			return Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
		} catch (IOException e) {
			return null;
		}
	}

	static int[] decode(byte[] image) {
		ByteBuffer data = MemoryUtil.memAlloc(image.length);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			data.put(image).flip();
			IntBuffer width = stack.mallocInt(1);
			IntBuffer height = stack.mallocInt(1);
			IntBuffer channels = stack.mallocInt(1);
			ByteBuffer rgba = STBImage.stbi_load_from_memory(data, width, height, channels, 4);
			if (rgba == null) {
				return null;
			}
			try {
				return square(rgba, width.get(0), height.get(0));
			} finally {
				STBImage.stbi_image_free(rgba);
			}
		} finally {
			MemoryUtil.memFree(data);
		}
	}

	/** Centre crop, averaged down to SIZE, with the corners cut away. */
	private static int[] square(ByteBuffer rgba, int width, int height) {
		int side = Math.min(width, height);
		int left = (width - side) / 2;
		int top = (height - side) / 2;
		int[] pixels = new int[SIZE * SIZE];
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				double dx = Math.max(0, Math.max(RADIUS - (x + 0.5), x + 0.5 - (SIZE - RADIUS)));
				double dy = Math.max(0, Math.max(RADIUS - (y + 0.5), y + 0.5 - (SIZE - RADIUS)));
				if (dx * dx + dy * dy > RADIUS * RADIUS) {
					continue;
				}
				int x1 = Math.max(x * side / SIZE + 1, (x + 1) * side / SIZE);
				int y1 = Math.max(y * side / SIZE + 1, (y + 1) * side / SIZE);
				long r = 0, g = 0, b = 0;
				int count = 0;
				for (int sy = y * side / SIZE; sy < y1; sy++) {
					for (int sx = x * side / SIZE; sx < x1; sx++) {
						int at = ((top + sy) * width + left + sx) * 4;
						r += rgba.get(at) & 0xFF;
						g += rgba.get(at + 1) & 0xFF;
						b += rgba.get(at + 2) & 0xFF;
						count++;
					}
				}
				pixels[y * SIZE + x] = 0xFF000000 | (int) (r / count) << 16 | (int) (g / count) << 8 | (int) (b / count);
			}
		}
		return pixels;
	}

	/** Client thread only. Null pixels mean the song has no cover. */
	static void use(int[] pixels) {
		loaded = pixels != null;
		accent = loaded ? BeatMap.dominantColor(pixels) : 0;
		if (loaded) {
			register(ID, pixels);
		}
	}

	/** Client thread only. Registering under the same id releases the previous texture. */
	static void register(Identifier id, int[] pixels) {
		NativeImage image = new NativeImage(SIZE, SIZE, false);
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				image.setPixel(x, y, pixels[y * SIZE + x]);
			}
		}
		Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> id.toString(), image));
	}

	/** The cover's standout colour, or 0 when there is none or the option is off. */
	static int accent() {
		return Settings.on(Settings.Key.COVER_COLOR) ? accent : 0;
	}

	static Identifier texture() {
		return loaded && Settings.on(Settings.Key.COVER_ART) ? ID : Glass.ALBUM_PLACEHOLDER;
	}
}
