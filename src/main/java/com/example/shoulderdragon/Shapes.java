package com.example.shoulderdragon;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** Светящиеся полупрозрачные фигуры для эффектов. */
public final class Shapes {
    private static final Identifier WHITE =
            Identifier.of(ShoulderDragonClient.MOD_ID, "textures/entity/white.png");

    public static RenderLayer layer() {
        return RenderLayers.entityTranslucent(WHITE);
    }

    public static RenderLayer layer(String texture) {
        return RenderLayers.entityTranslucent(
                Identifier.of(ShoulderDragonClient.MOD_ID, "textures/entity/" + texture + ".png"));
    }

    /** Вершина с текстурой и обычным освещением мира. */
    public static void textured(VertexConsumer buffer, MatrixStack.Entry entry, float x, float y, float z,
                                float u, float v, int color, int light) {
        buffer.vertex(entry, x, y, z).color(color).texture(u, v).overlay(OverlayTexture.DEFAULT_UV)
                .light(light).normal(entry, 0f, 1f, 0f);
    }

    /** Квадратик, повёрнутый к камере (матрица уже повёрнута). */
    public static void sprite(VertexConsumer buffer, MatrixStack.Entry entry, float half, int color) {
        textured(buffer, entry, -half, -half, 0, 0, 1, color, 0xF000F0);
        textured(buffer, entry, half, -half, 0, 1, 1, color, 0xF000F0);
        textured(buffer, entry, half, half, 0, 1, 0, color, 0xF000F0);
        textured(buffer, entry, -half, half, 0, 0, 0, color, 0xF000F0);
    }

    public static void vertex(VertexConsumer buffer, MatrixStack.Entry entry, float x, float y, float z, int color) {
        buffer.vertex(entry, x, y, z).color(color).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV)
                .light(0xF000F0).normal(entry, 0f, 1f, 0f);
    }

    public static int alpha(int color, float alpha) {
        return (color & 0x00FFFFFF) | (Math.round(Math.max(0f, Math.min(1f, alpha)) * 255) << 24);
    }

    /** Кольцо в плоскости XZ (vertical = false) или XY (vertical = true). */
    public static void ring(VertexConsumer buffer, MatrixStack.Entry entry, float inner, float outer,
                            boolean vertical, int color) {
        int parts = 40;
        for (int i = 0; i < parts; i++) {
            float a = (float) (Math.PI * 2 * i / parts);
            float b = (float) (Math.PI * 2 * (i + 1) / parts);
            point(buffer, entry, inner, a, vertical, color);
            point(buffer, entry, outer, a, vertical, color);
            point(buffer, entry, outer, b, vertical, color);
            point(buffer, entry, inner, b, vertical, color);
        }
    }

    private static void point(VertexConsumer buffer, MatrixStack.Entry entry, float r, float angle,
                              boolean vertical, int color) {
        float c = (float) Math.cos(angle) * r;
        float s = (float) Math.sin(angle) * r;
        vertex(buffer, entry, c, vertical ? s : 0f, vertical ? 0f : s, color);
    }

    public static void box(VertexConsumer buffer, MatrixStack.Entry entry,
                           float x0, float y0, float z0, float x1, float y1, float z1, int color) {
        float[][] faces = {
                {x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1},
                {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0},
                {x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0},
                {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1},
                {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0},
                {x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1}};
        for (float[] f : faces) {
            for (int i = 0; i < 4; i++) vertex(buffer, entry, f[i * 3], f[i * 3 + 1], f[i * 3 + 2], color);
        }
    }
}
