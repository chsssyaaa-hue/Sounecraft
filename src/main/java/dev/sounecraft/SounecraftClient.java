package dev.sounecraft;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public class SounecraftClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		LocalPlayer player = new LocalPlayer();

		KeyMapping playPause = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.sounecraft.play_pause",
				InputConstants.Type.KEYSYM,
				GLFW.GLFW_KEY_K,
				KeyMapping.Category.register(Identifier.fromNamespaceAndPath("sounecraft", "main"))));

		KeyMapping openMenu = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.sounecraft.open_menu",
				InputConstants.Type.KEYSYM,
				GLFW.GLFW_KEY_H,
				playPause.getCategory()));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (playPause.consumeClick()) {
				player.toggle();
			}
			while (openMenu.consumeClick()) {
				if (client.screen == null) {
					client.setScreen(new SounecraftScreen(null, player));
				}
			}
			player.tick();
			Concert.tick(client, player);
		});

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("sounecraft", "world_lyrics"),
				(graphics, delta) -> WorldLyrics.render(graphics, player));

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("sounecraft", "dynamic_island"),
				(graphics, delta) -> DynamicIsland.render(graphics, player));

		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof PauseScreen) {
				addPauseButton(screen, player);
			}
		});
	}

	/** Puts the Sounecraft button right above Options and moves the rows below it down. */
	private static void addPauseButton(Screen screen, LocalPlayer player) {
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
						button -> Screens.getClient(screen).setScreen(new SounecraftScreen(screen, player)))
				.bounds(x, y, 204, 20)
				.build());
	}
}
