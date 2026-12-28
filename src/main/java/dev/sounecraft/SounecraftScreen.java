package dev.sounecraft;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

public class SounecraftScreen extends Screen {
	private final Screen parent;
	private List<String> files = List.of();

	public SounecraftScreen(Screen parent) {
		super(Component.literal("Sounecraft"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		files = listMusicFolder();
		addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
				.bounds(width / 2 - 100, height - 40, 200, 20)
				.build());
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics, mouseX, mouseY, delta);
		graphics.drawCenteredString(font, title, width / 2, 20, 0xFFFFFFFF);

		int y = 36;
		graphics.drawCenteredString(font, "Music folder:", width / 2, y, 0xFFAAAAAA);
		for (var line : font.split(Component.literal(LocalPlayer.musicFolder().toString()), width - 20)) {
			y += 10;
			graphics.drawCenteredString(font, line, width / 2, y, 0xFFFFFFFF);
		}
		y += 16;
		graphics.drawCenteredString(font, "Contents (" + files.size() + "):", width / 2, y, 0xFFAAAAAA);
		for (String name : files) {
			y += 10;
			if (y > height - 54) {
				break;
			}
			graphics.drawCenteredString(font, name, width / 2, y, 0xFFFFFFFF);
		}
	}

	private static List<String> listMusicFolder() {
		try (Stream<Path> list = Files.list(LocalPlayer.musicFolder())) {
			return list.map(p -> p.getFileName().toString() + (Files.isDirectory(p) ? "/" : ""))
					.sorted()
					.toList();
		} catch (IOException e) {
			return List.of("Cannot read folder: " + e.getClass().getSimpleName());
		}
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}
}
