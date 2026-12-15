package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/** Бег сам включается, пока зажато «вперёд». Остальные правила бега (голод, вода) решает игра. */
public final class AutoSprint {
    private static boolean forced;

    public static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null) {
            forced = false;
            return;
        }
        boolean go = DragonConfig.get().autoSprint && client.currentScreen == null
                && client.options.forwardKey.isPressed() && !player.isSneaking();
        if (go) {
            client.options.sprintKey.setPressed(true);
            forced = true;
        } else if (forced) {
            client.options.sprintKey.setPressed(false);
            forced = false;
        }
    }
}
