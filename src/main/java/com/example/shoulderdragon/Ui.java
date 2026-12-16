package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Гладкие фигуры. Круг или значок один раз рисуется в картинку в настоящих пикселях экрана,
 * а дальше выводится одним прямоугольником. Сотни мелких fill() в GUI Minecraft сильно роняют FPS.
 */
public final class Ui {
    private record Shape(float[] icon, int size, int thickness) {}

    private record Texture(Identifier id, int size) {}

    private static final Map<Shape, Texture> CACHE = new HashMap<>();
    private static int made;

    /** Сколько настоящих пикселей экрана в одной единице GUI, с учётом увеличения панели HUD. */
    private static float begin(DrawContext context) {
        float scale = Math.max(1f, (float) MinecraftClient.getInstance().getWindow().getScaleFactor()
                * Hud.currentScale());
        context.getMatrices().pushMatrix();
        context.getMatrices().scale(1f / scale, 1f / scale);
        return scale;
    }

    /** Насколько пиксель (x, y) закрыт фигурой: от 0 до 1. */
    private interface Coverage {
        float at(int x, int y);
    }

    private static Texture texture(Shape key, int size, Coverage coverage) {
        Texture texture = CACHE.get(key);
        if (texture != null) return texture;
        NativeImage image = new NativeImage(size, size, false);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int alpha = Math.round(Math.max(0f, Math.min(1f, coverage.at(x, y))) * 255);
                image.setColorArgb(x, y, alpha << 24 | 0xFFFFFF);
            }
        }
        Identifier id = Identifier.of(ShoulderDragonClient.MOD_ID, "shape/" + made++);
        MinecraftClient.getInstance().getTextureManager()
                .registerTexture(id, new NativeImageBackedTexture(id::toString, image));
        texture = new Texture(id, size);
        CACHE.put(key, texture);
        return texture;
    }

    /** Круг радиуса r в картинке 2r x 2r. */
    private static Texture disc(int r) {
        return texture(new Shape(null, r, 0), r * 2,
                (x, y) -> r - (float) Math.hypot(x + 0.5f - r, y + 0.5f - r) + 0.5f);
    }

    /** Четверть круга: right и bottom выбирают, какой это угол. */
    private static void corner(DrawContext context, Texture disc, int x, int y, boolean right, boolean bottom,
                               int color) {
        int r = disc.size() / 2;
        context.drawTexture(RenderPipelines.GUI_TEXTURED, disc.id(), x, y, right ? r : 0, bottom ? r : 0,
                r, r, disc.size(), disc.size(), color);
    }

    public static void round(DrawContext context, int x, int y, int w, int h, int radius, int color) {
        float s = begin(context);
        int px = Math.round(x * s), py = Math.round(y * s), pw = Math.round(w * s), ph = Math.round(h * s);
        int r = Math.min(Math.round(radius * s), Math.min(pw, ph) / 2);
        if (r <= 0) {
            context.fill(px, py, px + pw, py + ph, color);
        } else {
            Texture disc = disc(r);
            corner(context, disc, px, py, false, false, color);
            corner(context, disc, px + pw - r, py, true, false, color);
            corner(context, disc, px, py + ph - r, false, true, color);
            corner(context, disc, px + pw - r, py + ph - r, true, true, color);
            if (pw > r * 2) context.fill(px + r, py, px + pw - r, py + ph, color);
            if (ph > r * 2) {
                context.fill(px, py + r, px + r, py + ph - r, color);
                context.fill(px + pw - r, py + r, px + pw, py + ph - r, color);
            }
        }
        context.getMatrices().popMatrix();
    }

    /** Скруглённый прямоугольник с переходом цвета слева направо. */
    public static void gradient(DrawContext context, int x, int y, int w, int h, int radius, int from, int to) {
        float s = begin(context);
        int px = Math.round(x * s), py = Math.round(y * s), pw = Math.round(w * s), ph = Math.round(h * s);
        int r = Math.min(Math.round(radius * s), Math.min(pw, ph) / 2);
        if (r > 0) {
            Texture disc = disc(r);
            corner(context, disc, px, py, false, false, from);
            corner(context, disc, px, py + ph - r, false, true, from);
            corner(context, disc, px + pw - r, py, true, false, to);
            corner(context, disc, px + pw - r, py + ph - r, true, true, to);
            if (ph > r * 2) {
                context.fill(px, py + r, px + r, py + ph - r, from);
                context.fill(px + pw - r, py + r, px + pw, py + ph - r, to);
            }
        }
        if (pw > r * 2) {
            // fillGradient идёт сверху вниз, поэтому поворачиваем его набок
            context.getMatrices().translate(px + r, py + ph);
            context.getMatrices().rotate((float) (-Math.PI / 2));
            context.fillGradient(0, 0, ph, pw - r * 2, from, to);
        }
        context.getMatrices().popMatrix();
    }

    public static void circle(DrawContext context, int cx, int cy, float radius, int color) {
        float s = begin(context);
        int r = Math.max(1, Math.round(radius * s));
        Texture disc = disc(r);
        context.drawTexture(RenderPipelines.GUI_TEXTURED, disc.id(), Math.round(cx * s) - r, Math.round(cy * s) - r, 0, 0,
                r * 2, r * 2, r * 2, r * 2, color);
        context.getMatrices().popMatrix();
    }

    /** Значок из отрезков в сетке 16x16. */
    public static void icon(DrawContext context, float[] lines, int x, int y, int size, float thickness, int color) {
        float s = begin(context);
        int box = Math.round(size * s);
        float unit = box / 16f;
        float half = thickness * unit / 2f;
        int margin = 2;
        Texture texture = texture(new Shape(lines, box, Math.round(thickness * 10)), box + margin * 2, (i, j) -> {
            float best = Float.MAX_VALUE;
            for (int k = 0; k + 3 < lines.length; k += 4) {
                best = Math.min(best, distance((i - margin + 0.5f) / unit, (j - margin + 0.5f) / unit,
                        lines[k], lines[k + 1], lines[k + 2], lines[k + 3]) * unit);
            }
            return half + 0.5f - best;
        });
        context.drawTexture(RenderPipelines.GUI_TEXTURED, texture.id(), Math.round(x * s) - margin, Math.round(y * s) - margin, 0, 0,
                texture.size(), texture.size(), texture.size(), texture.size(), color);
        context.getMatrices().popMatrix();
    }

    private static float distance(float px, float py, float ax, float ay, float bx, float by) {
        float dx = bx - ax, dy = by - ay;
        float length = dx * dx + dy * dy;
        float t = length == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / length));
        float ex = px - ax - dx * t, ey = py - ay - dy * t;
        return (float) Math.sqrt(ex * ex + ey * ey);
    }

    public static final float[] BOLT = {9, 1.5f, 4.5f, 9, 4.5f, 9, 8, 9, 8, 9, 7, 14.5f, 7, 14.5f, 11.5f, 7, 11.5f, 7, 8, 7};
    public static final float[] GLOBE = {5.5f, 2, 10.5f, 2, 10.5f, 2, 14, 5.5f, 14, 5.5f, 14, 10.5f, 14, 10.5f,
            10.5f, 14, 10.5f, 14, 5.5f, 14, 5.5f, 14, 2, 10.5f, 2, 10.5f, 2, 5.5f, 2, 5.5f, 5.5f, 2,
            2, 8, 14, 8};
    public static final float[] SERVER = {2.5f, 3, 13.5f, 3, 13.5f, 3, 13.5f, 6.5f, 13.5f, 6.5f, 2.5f, 6.5f,
            2.5f, 6.5f, 2.5f, 3, 2.5f, 9.5f, 13.5f, 9.5f, 13.5f, 9.5f, 13.5f, 13, 13.5f, 13, 2.5f, 13,
            2.5f, 13, 2.5f, 9.5f};
    public static final float[] RUN = {2, 8, 13.5f, 8, 9, 3.5f, 13.5f, 8, 9, 12.5f, 13.5f, 8};

    public static final float[] DOTS = {3, 3, 6, 6, 13, 3, 10, 6, 3, 13, 6, 10, 13, 13, 10, 10};
    public static final float[] CLOCK = {5.5f, 2, 10.5f, 2, 10.5f, 2, 14, 5.5f, 14, 5.5f, 14, 10.5f, 14, 10.5f,
            10.5f, 14, 10.5f, 14, 5.5f, 14, 5.5f, 14, 2, 10.5f, 2, 10.5f, 2, 5.5f, 2, 5.5f, 5.5f, 2,
            8, 8, 8, 4.5f, 8, 8, 10.5f, 9.5f};
    public static final float[] POTION = {6.5f, 2, 9.5f, 2, 9.5f, 2, 9.5f, 6.5f, 9.5f, 6.5f, 13, 13, 13, 13, 3, 13,
            3, 13, 6.5f, 6.5f, 6.5f, 6.5f, 6.5f, 2, 5, 9.5f, 11, 9.5f};

    public static final float[] WING = {2, 13, 4, 6, 4, 6, 9, 3, 9, 3, 15, 2, 15, 2, 13, 8, 13, 8, 11, 7,
            11, 7, 9, 11, 9, 11, 7, 10, 7, 10, 2, 13, 4, 6, 7, 10, 9, 3, 11, 7};
    public static final float[] SPARKLE = {8, 1, 9.6f, 6.4f, 9.6f, 6.4f, 15, 8, 15, 8, 9.6f, 9.6f, 9.6f, 9.6f, 8, 15,
            8, 15, 6.4f, 9.6f, 6.4f, 9.6f, 1, 8, 1, 8, 6.4f, 6.4f, 6.4f, 6.4f, 8, 1};
    public static final float[] MOUNTAIN = {1, 13, 6, 5, 6, 5, 9, 9, 9, 9, 11, 7, 11, 7, 15, 13, 15, 13, 1, 13,
            12.5f, 3, 12.6f, 3};
    public static final float[] SCREEN = {1, 3, 15, 3, 15, 3, 15, 11, 15, 11, 1, 11, 1, 11, 1, 3, 8, 11, 8, 14,
            5, 14, 11, 14};
    public static final float[] SHIELD = {8, 1, 14, 3.5f, 14, 3.5f, 13, 10, 13, 10, 8, 15, 8, 15, 3, 10,
            3, 10, 2, 3.5f, 2, 3.5f, 8, 1};
    public static final float[] OUTLINE_HEART = {8, 14, 2, 8, 2, 8, 2, 5, 2, 5, 4.5f, 3, 4.5f, 3, 8, 5.5f,
            8, 5.5f, 11.5f, 3, 11.5f, 3, 14, 5, 14, 5, 14, 8, 14, 8, 8, 14};
    public static final float[] GEAR = {13.16f, 6.81f, 15.13f, 7f, 15.13f, 7f, 15.13f, 9f, 15.13f, 9f, 13.16f, 9.19f, 13.16f, 9.19f, 12.49f, 10.81f, 12.49f, 10.81f, 13.75f, 12.33f, 13.75f, 12.33f, 12.33f, 13.75f, 12.33f, 13.75f, 10.81f, 12.49f, 10.81f, 12.49f, 9.19f, 13.16f, 9.19f, 13.16f, 9f, 15.13f, 9f, 15.13f, 7f, 15.13f, 7f, 15.13f, 6.81f, 13.16f, 6.81f, 13.16f, 5.19f, 12.49f, 5.19f, 12.49f, 3.67f, 13.75f, 3.67f, 13.75f, 2.25f, 12.33f, 2.25f, 12.33f, 3.51f, 10.81f, 3.51f, 10.81f, 2.84f, 9.19f, 2.84f, 9.19f, 0.87f, 9f, 0.87f, 9f, 0.87f, 7f, 0.87f, 7f, 2.84f, 6.81f, 2.84f, 6.81f, 3.51f, 5.19f, 3.51f, 5.19f, 2.25f, 3.67f, 2.25f, 3.67f, 3.67f, 2.25f, 3.67f, 2.25f, 5.19f, 3.51f, 5.19f, 3.51f, 6.81f, 2.84f, 6.81f, 2.84f, 7f, 0.87f, 7f, 0.87f, 9f, 0.87f, 9f, 0.87f, 9.19f, 2.84f, 9.19f, 2.84f, 10.81f, 3.51f, 10.81f, 3.51f, 12.33f, 2.25f, 12.33f, 2.25f, 13.75f, 3.67f, 13.75f, 3.67f, 12.49f, 5.19f, 12.49f, 5.19f, 13.16f, 6.81f, 10.3f, 8f, 9.63f, 9.63f, 9.63f, 9.63f, 8f, 10.3f, 8f, 10.3f, 6.37f, 9.63f, 6.37f, 9.63f, 5.7f, 8f, 5.7f, 8f, 6.37f, 6.37f, 6.37f, 6.37f, 8f, 5.7f, 8f, 5.7f, 9.63f, 6.37f, 9.63f, 6.37f, 10.3f, 8f};

    public static final float[] STAR = {8, 1.5f, 9.8f, 6, 9.8f, 6, 14.5f, 6.3f, 14.5f, 6.3f, 10.9f, 9.4f,
            10.9f, 9.4f, 12, 14, 12, 14, 8, 11.4f, 8, 11.4f, 4, 14, 4, 14, 5.1f, 9.4f, 5.1f, 9.4f, 1.5f, 6.3f,
            1.5f, 6.3f, 6.2f, 6, 6.2f, 6, 8, 1.5f};
    public static final float[] SEARCH = {4, 3, 9, 3, 9, 3, 11, 5, 11, 5, 11, 9, 11, 9, 9, 11, 9, 11, 4, 11,
            4, 11, 2, 9, 2, 9, 2, 5, 2, 5, 4, 3, 10.5f, 10.5f, 14, 14};
    public static final float[] DOWN = {3, 6, 8, 11, 8, 11, 13, 6};
    public static final float[] UP = {3, 10, 8, 5, 8, 5, 13, 10};
    public static final float[] NEXT = {6, 3, 11, 8, 11, 8, 6, 13};

    public static final float[] TARGET_ICON = {8, 3, 11.5f, 4.5f, 11.5f, 4.5f, 13, 8, 13, 8, 11.5f, 11.5f,
            11.5f, 11.5f, 8, 13, 8, 13, 4.5f, 11.5f, 4.5f, 11.5f, 3, 8, 3, 8, 4.5f, 4.5f, 4.5f, 4.5f, 8, 3,
            8, 1, 8, 5, 8, 11, 8, 15, 1, 8, 5, 8, 11, 8, 15, 8};
    public static final float[] FOLDER = {1.5f, 3.5f, 6, 3.5f, 6, 3.5f, 8, 5.5f, 8, 5.5f, 14.5f, 5.5f, 14.5f, 5.5f,
            14.5f, 13, 14.5f, 13, 1.5f, 13, 1.5f, 13, 1.5f, 3.5f, 1.5f, 8, 14.5f, 8};
    public static final float[] PALETTE = {8, 1.5f, 13, 3.5f, 13, 3.5f, 14.5f, 8, 14.5f, 8, 11, 9, 11, 9, 9.5f, 11,
            9.5f, 11, 10, 14, 10, 14, 5, 13.5f, 5, 13.5f, 1.5f, 9, 1.5f, 9, 2.5f, 4.5f, 2.5f, 4.5f, 8, 1.5f,
            5, 6, 5.2f, 6, 9, 5, 9.2f, 5, 5, 10, 5.2f, 10};
    public static final float[] CLIP = {11, 4.5f, 5.5f, 10, 5.5f, 10, 5.5f, 11.5f, 5.5f, 11.5f, 7, 11.5f, 7, 11.5f,
            13.5f, 5, 13.5f, 5, 13.5f, 2.5f, 13.5f, 2.5f, 11, 1.5f, 11, 1.5f, 3, 9.5f, 3, 9.5f, 3, 13,
            3, 13, 6, 14.5f, 6, 14.5f, 9, 13.5f, 9, 13.5f, 14, 8.5f};
    public static final float[] POWER = {8, 1.5f, 8, 8, 5, 3.5f, 2.5f, 6.5f, 2.5f, 6.5f, 2.5f, 10, 2.5f, 10, 5, 13.5f,
            5, 13.5f, 8, 14.5f, 8, 14.5f, 11, 13.5f, 11, 13.5f, 13.5f, 10, 13.5f, 10, 13.5f, 6.5f,
            13.5f, 6.5f, 11, 3.5f};

    public static final float[] CROSS = {3, 3, 13, 13, 13, 3, 3, 13};

    public static final float[] HEART = {8, 13, 3, 8, 3, 8, 3, 5.5f, 3, 5.5f, 5.5f, 4, 5.5f, 4, 8, 6.5f,
            8, 6.5f, 10.5f, 4, 10.5f, 4, 13, 5.5f, 13, 5.5f, 13, 8, 13, 8, 8, 13,
            5.5f, 6.5f, 10.5f, 6.5f, 5.5f, 8, 10.5f, 8, 8, 7, 8, 11};
}
