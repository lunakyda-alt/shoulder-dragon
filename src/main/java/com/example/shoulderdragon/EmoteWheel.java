package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.math.MathHelper;

/** Колесо эмоций: зажал K, навёл мышь на нужную, отпустил. */
public class EmoteWheel extends Screen {
    private static final int RADIUS = 74;
    private static final int DISC = 26;
    private final KeyBinding key;
    private int ticks;
    private int hovered = -1;

    public EmoteWheel(KeyBinding key) {
        super(Fonts.regular("Emotes"));
        this.key = key;
    }

    private int centerX() {
        return width / 2;
    }

    private int centerY() {
        return height / 2;
    }

    private double angle(int slot) {
        return -Math.PI / 2 + slot * Math.PI / 4;
    }

    private int pick(double mx, double my) {
        double dx = mx - centerX(), dy = my - centerY();
        if (dx * dx + dy * dy < 22 * 22) return -1;
        double a = Math.atan2(dy, dx) + Math.PI / 2;
        return Math.floorMod((int) Math.round(a / (Math.PI / 4)), 8);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        int accent = DragonConfig.get().accentColor();
        hovered = pick(mouseX, mouseY);
        context.fill(0, 0, width, height, 0x80050709);
        int cx = centerX(), cy = centerY();
        Ui.circle(context, cx, cy, RADIUS + DISC + 8, 0x40101319);
        for (int i = 0; i < 8; i++) {
            int x = cx + (int) Math.round(Math.cos(angle(i)) * RADIUS);
            int y = cy + (int) Math.round(Math.sin(angle(i)) * RADIUS);
            boolean filled = Emotes.SLOTS[i] != null;
            boolean over = i == hovered && filled;
            Ui.circle(context, x, y, DISC + (over ? 3 : 0), over ? accent : filled ? 0xE0222735 : 0xB0161A24);
            if (filled) {
                Ui.icon(context, Ui.SPARKLE, x - 8, y - 8, 16, 1.2f, 0xFFFFFFFF);
            } else {
                Fonts.draw(context, String.valueOf(i + 1), x - Fonts.width(String.valueOf(i + 1)) / 2, y - 4, 0xFF4B5262);
            }
        }
        String name = hovered >= 0 && Emotes.SLOTS[hovered] != null ? Fonts.tr("emote." + Emotes.SLOTS[hovered]) : "";
        if (!name.isEmpty()) {
            Fonts.drawBold(context, name, cx - Fonts.boldWidth(name) / 2, cy - 4, 0xFFFFFFFF);
        }
    }

    @Override
    public void tick() {
        ticks++;
        if (!key.isPressed()) {
            MinecraftClient client = MinecraftClient.getInstance();
            int choice = hovered;
            // быстрое нажатие без выбора запускает первую эмоцию
            if (choice < 0 && ticks < 10) choice = 0;
            client.setScreen(null);
            Emotes.play(choice);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
