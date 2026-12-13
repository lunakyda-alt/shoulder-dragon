package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/** Свой прицел и панель с FPS и координатами. */
public final class Hud {
    public static void register() {
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (context, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (DragonConfig.get().crosshair && client.options.getPerspective().isFirstPerson()
                    && !client.options.hudHidden) {
                crosshair(context);
            } else {
                vanilla.render(context, tickCounter);
            }
        });
        HudElementRegistry.addLast(Identifier.of(ShoulderDragonClient.MOD_ID, "info"), (context, tickCounter) -> info(context));
    }

    private static void crosshair(DrawContext context) {
        DragonConfig config = DragonConfig.get();
        int cx = context.getScaledWindowWidth() / 2;
        int cy = context.getScaledWindowHeight() / 2;
        int size = config.crosshairSize;
        int color = config.accentColor();
        switch (config.crosshairStyle) {
            case CROSS -> {
                int gap = 2;
                context.fill(cx - gap - size, cy, cx - gap, cy + 1, color);
                context.fill(cx + gap + 1, cy, cx + gap + 1 + size, cy + 1, color);
                context.fill(cx, cy - gap - size, cx + 1, cy - gap, color);
                context.fill(cx, cy + gap + 1, cx + 1, cy + gap + 1 + size, color);
            }
            case DOT -> Ui.circle(context, cx, cy, Math.max(1, size / 3f), color);
            case CIRCLE -> {
                for (int i = 0; i < 48; i++) {
                    double a = Math.PI * 2 * i / 48;
                    int x = cx + (int) Math.round(Math.cos(a) * size);
                    int y = cy + (int) Math.round(Math.sin(a) * size);
                    context.fill(x, y, x + 1, y + 1, color);
                }
                context.fill(cx, cy, cx + 1, cy + 1, color);
            }
        }
    }

    private static void info(DrawContext context) {
        DragonConfig config = DragonConfig.get();
        MinecraftClient client = MinecraftClient.getInstance();
        if (!config.infoHud || client.player == null || client.options.hudHidden
                || client.getDebugHud().shouldShowDebugHud()) return;
        String[] lines = {
                "FPS  " + client.getCurrentFps(),
                "XYZ  " + client.player.getBlockX() + " " + client.player.getBlockY() + " " + client.player.getBlockZ()
        };
        int width = 0;
        for (String line : lines) width = Math.max(width, client.textRenderer.getWidth(line));
        Ui.round(context, 6, 6, width + 16, 30, 6, 0xC0201418);
        Ui.round(context, 9, 11, 2, 20, 1, config.accentColor());
        for (int i = 0; i < lines.length; i++) {
            context.drawText(client.textRenderer, lines[i], 15, 11 + i * 11, 0xFFEDE3E6, false);
        }
    }
}
