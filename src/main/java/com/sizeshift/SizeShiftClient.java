package com.sizeshift;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/**
 * Keybinds: G = grow, H = shrink, J = reset to normal size.
 * Hold G or H to keep changing size. Change keys in Options > Controls.
 */
public class SizeShiftClient implements ClientModInitializer {
	private static KeyBinding growKey;
	private static KeyBinding shrinkKey;
	private static KeyBinding resetKey;
	private int cooldown = 0;

	@Override
	public void onInitializeClient() {
		EntityRendererRegistry.register(ModEntities.SCALED_BLOCK, ScaledBlockRenderer::new);
		MiningClient.init();

		growKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
			"key.sizeshift.grow", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.sizeshift"));
		shrinkKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
			"key.sizeshift.shrink", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, "category.sizeshift"));
		resetKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
			"key.sizeshift.reset", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, "category.sizeshift"));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.player == null) {
				return;
			}

			if (resetKey.wasPressed()) {
				client.player.networkHandler.sendChatCommand("size reset");
			}

			if (cooldown > 0) {
				cooldown--;
			}

			if (cooldown == 0 && growKey.isPressed()) {
				client.player.networkHandler.sendChatCommand("size grow");
				cooldown = 3;
			} else if (cooldown == 0 && shrinkKey.isPressed()) {
				client.player.networkHandler.sendChatCommand("size shrink");
				cooldown = 3;
			}
		});
	}
}
