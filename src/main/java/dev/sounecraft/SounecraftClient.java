package dev.sounecraft;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

public class SounecraftClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof PauseScreen) {
				addPauseButton(screen);
			}
		});
	}

	/** Puts the Sounecraft button right above Options and moves the rows below it down. */
	private static void addPauseButton(Screen screen) {
		List<AbstractWidget> widgets = Screens.getButtons(screen);
		String optionsText = Component.translatable("menu.options").getString();

		AbstractWidget options = widgets.stream()
				.filter(w -> w.getMessage().getString().equals(optionsText))
				.findFirst()
				.orElse(null);
		if (options == null) {
			return; // e.g. the F3+Esc pause screen, which has no buttons
		}

		int x = options.getX();
		int y = options.getY();
		for (AbstractWidget widget : widgets) {
			if (widget.getY() >= y) {
				widget.setY(widget.getY() + 24);
			}
		}

		widgets.add(Button.builder(Component.literal("Sounecraft"),
						button -> Screens.getClient(screen).setScreen(new SounecraftScreen(screen)))
				.bounds(x, y, 204, 20)
				.build());
	}
}
