package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Свои клавиши для функций (значок скрепки в меню). Работают только в игре, не в окнах. */
public final class Binds {
    private static final Set<String> HELD = new HashSet<>();

    public static void tick(MinecraftClient client) {
        Map<String, Integer> binds = DragonConfig.get().binds;
        if (client.player == null || binds.isEmpty()) return;
        long window = client.getWindow().getHandle();
        for (Map.Entry<String, Integer> bind : binds.entrySet()) {
            boolean down = GLFW.glfwGetKey(window, bind.getValue()) == GLFW.GLFW_PRESS;
            if (!down) {
                HELD.remove(bind.getKey());
            } else if (HELD.add(bind.getKey()) && client.currentScreen == null) {
                Modules.build().stream().filter(m -> m.key().equals(bind.getKey())).findFirst()
                        .ifPresent(Modules::toggle);
                DragonConfig.save();
            }
        }
    }
}
