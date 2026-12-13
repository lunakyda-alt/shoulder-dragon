package com.example.shoulderdragon;

import net.minecraft.client.gui.DrawContext;

/** Скруглённые прямоугольники и круги со сглаженным краем. */
public final class Ui {
    public static void round(DrawContext context, int x, int y, int w, int h, int radius, int color) {
        // рисуем в двойном разрешении, чтобы углы были гладкими
        context.getMatrices().pushMatrix();
        context.getMatrices().scale(0.5f, 0.5f);
        rounded(context, x * 2, y * 2, w * 2, h * 2, Math.min(radius * 2, Math.min(w, h)), color);
        context.getMatrices().popMatrix();
    }

    private static void rounded(DrawContext context, int x, int y, int w, int h, int r, int color) {
        int alpha = color >>> 24;
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            double exact = r - Math.sqrt(r * r - dy * dy);
            int inset = (int) Math.ceil(exact);
            int soft = ((int) (alpha * (inset - exact)) << 24) | (color & 0xFFFFFF);
            for (int row : new int[] {y + i, y + h - 1 - i}) {
                context.fill(x + inset, row, x + w - inset, row + 1, color);
                if (inset > 0) {
                    context.fill(x + inset - 1, row, x + inset, row + 1, soft);
                    context.fill(x + w - inset, row, x + w - inset + 1, row + 1, soft);
                }
            }
        }
        context.fill(x, y + r, x + w, y + h - r, color);
    }

    public static void circle(DrawContext context, int cx, int cy, float radius, int color) {
        int r = Math.max(1, Math.round(radius));
        round(context, cx - r, cy - r, r * 2, r * 2, r, color);
    }

    /** Значок из строк, где '#' это закрашенный пиксель. */
    public static void icon(DrawContext context, String[] rows, int x, int y, int color) {
        for (int j = 0; j < rows.length; j++) {
            for (int i = 0; i < rows[j].length(); i++) {
                if (rows[j].charAt(i) == '#') context.fill(x + i, y + j, x + i + 1, y + j + 1, color);
            }
        }
    }
}
