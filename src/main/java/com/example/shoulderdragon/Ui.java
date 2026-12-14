package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Гладкие фигуры: считаются по настоящим пикселям экрана, со сглаживанием краёв. */
public final class Ui {
    private static int begin(DrawContext context) {
        int scale = Math.max(1, (int) MinecraftClient.getInstance().getWindow().getScaleFactor());
        context.getMatrices().pushMatrix();
        context.getMatrices().scale(1f / scale, 1f / scale);
        return scale;
    }

    private static int fade(int color, float coverage) {
        return (color & 0xFFFFFF) | (Math.round((color >>> 24) * Math.min(1f, coverage)) << 24);
    }

    public static void round(DrawContext context, int x, int y, int w, int h, int radius, int color) {
        int s = begin(context);
        int px = x * s, py = y * s, pw = w * s, ph = h * s;
        int r = Math.min(radius * s, Math.min(pw, ph) / 2);
        for (int i = 0; i < r; i++) {
            // четыре пробы на строку дают ровный край и на пологой, и на крутой части дуги
            double[] edge = new double[4];
            for (int k = 0; k < 4; k++) {
                double dy = r - (i + (k + 0.5) / 4);
                edge[k] = r - Math.sqrt(Math.max(0, r * r - dy * dy));
            }
            int first = (int) Math.floor(edge[3]);
            int solid = (int) Math.ceil(edge[0]);
            for (int row : new int[] {py + i, py + ph - 1 - i}) {
                for (int column = first; column < solid; column++) {
                    double cover = 0;
                    for (double e : edge) cover += Math.max(0, Math.min(1, column + 1 - e));
                    int c = fade(color, (float) (cover / 4));
                    context.fill(px + column, row, px + column + 1, row + 1, c);
                    context.fill(px + pw - column - 1, row, px + pw - column, row + 1, c);
                }
                context.fill(px + solid, row, px + pw - solid, row + 1, color);
            }
        }
        context.fill(px, py + r, px + pw, py + ph - r, color);
        context.getMatrices().popMatrix();
    }

    public static void circle(DrawContext context, int cx, int cy, float radius, int color) {
        int r = Math.max(1, Math.round(radius));
        round(context, cx - r, cy - r, r * 2, r * 2, r, color);
    }

    /**
     * Векторный значок. Отрезки заданы четвёрками x1, y1, x2, y2 в клетке 16x16,
     * size задаёт размер клетки на экране.
     */
    public static void icon(DrawContext context, float[] lines, int x, int y, int size, float thickness, int color) {
        int s = begin(context);
        float unit = size * s / 16f;
        float half = thickness * unit / 2;
        int box = size * s;
        for (int j = -2; j < box + 2; j++) {
            int start = 0;
            int last = 0;
            for (int i = -2; i <= box + 2; i++) {
                int c = 0;
                if (i < box + 2) {
                    float best = Float.MAX_VALUE;
                    for (int k = 0; k + 3 < lines.length; k += 4) {
                        best = Math.min(best, distance((i + 0.5f) / unit, (j + 0.5f) / unit,
                                lines[k], lines[k + 1], lines[k + 2], lines[k + 3]) * unit);
                    }
                    float cover = half + 0.5f - best;
                    if (cover > 0.03f) c = fade(color, Math.round(Math.min(1f, cover) * 8) / 8f);
                }
                // соседние пиксели одного цвета рисуются одним прямоугольником
                if (c != last) {
                    if (last != 0) context.fill(x * s + start, y * s + j, x * s + i, y * s + j + 1, last);
                    start = i;
                    last = c;
                }
            }
        }
        context.getMatrices().popMatrix();
    }

    private static float distance(float px, float py, float ax, float ay, float bx, float by) {
        float dx = bx - ax, dy = by - ay;
        float length = dx * dx + dy * dy;
        float t = length == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / length));
        float ex = px - ax - dx * t, ey = py - ay - dy * t;
        return (float) Math.sqrt(ex * ex + ey * ey);
    }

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
    public static final float[] GEAR = {8, 1, 8, 4, 8, 12, 8, 15, 1, 8, 4, 8, 12, 8, 15, 8, 3, 3, 5, 5,
            11, 11, 13, 13, 13, 3, 11, 5, 5, 11, 3, 13, 6, 5, 10, 5, 10, 5, 11, 6, 11, 6, 11, 10,
            11, 10, 10, 11, 10, 11, 6, 11, 6, 11, 5, 10, 5, 10, 5, 6, 5, 6, 6, 5};

    public static final float[] STAR = {8, 1.5f, 9.8f, 6, 9.8f, 6, 14.5f, 6.3f, 14.5f, 6.3f, 10.9f, 9.4f,
            10.9f, 9.4f, 12, 14, 12, 14, 8, 11.4f, 8, 11.4f, 4, 14, 4, 14, 5.1f, 9.4f, 5.1f, 9.4f, 1.5f, 6.3f,
            1.5f, 6.3f, 6.2f, 6, 6.2f, 6, 8, 1.5f};
    public static final float[] SEARCH = {4, 3, 9, 3, 9, 3, 11, 5, 11, 5, 11, 9, 11, 9, 9, 11, 9, 11, 4, 11,
            4, 11, 2, 9, 2, 9, 2, 5, 2, 5, 4, 3, 10.5f, 10.5f, 14, 14};
    public static final float[] DOWN = {3, 6, 8, 11, 8, 11, 13, 6};
    public static final float[] UP = {3, 10, 8, 5, 8, 5, 13, 10};
    public static final float[] NEXT = {6, 3, 11, 8, 11, 8, 6, 13};

    public static final float[] CROSS = {3, 3, 13, 13, 13, 3, 3, 13};

    public static final float[] HEART = {8, 13, 3, 8, 3, 8, 3, 5.5f, 3, 5.5f, 5.5f, 4, 5.5f, 4, 8, 6.5f,
            8, 6.5f, 10.5f, 4, 10.5f, 4, 13, 5.5f, 13, 5.5f, 13, 8, 13, 8, 8, 13,
            5.5f, 6.5f, 10.5f, 6.5f, 5.5f, 8, 10.5f, 8, 8, 7, 8, 11};
}
