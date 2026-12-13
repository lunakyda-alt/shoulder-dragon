package com.example.shoulderdragon;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class ShoulderDragonClient implements ClientModInitializer {
    public static final String MOD_ID = "shoulderdragon";

    @Override
    public void onInitializeClient() {
        DragonConfig.load();

        KeyBinding openMenu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.shoulderdragon.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J,
                KeyBinding.Category.create(Identifier.of(MOD_ID, "main"))));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenu.wasPressed()) {
                if (client.currentScreen == null && client.player != null) {
                    client.setScreen(new DragonScreen());
                }
            }
        });

        // Дракончик на плече и на голове (рисуется вместе с игроком)
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer<?> playerRenderer) {
                helper.register(new DragonFeatureRenderer(playerRenderer));
            }
        });

        // Летающий дракончик (рисуется в мире, виден и от первого лица)
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(FlyingDragonRenderer::render);
    }
}
