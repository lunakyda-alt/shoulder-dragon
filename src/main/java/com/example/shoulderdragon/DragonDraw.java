package com.example.shoulderdragon;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import java.util.function.BiConsumer;

/** Переносит модель DragonMesh в игру. */
public final class DragonDraw {
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float BASE_SCALE = 0.65f;
    private static final Identifier SCALES =
            Identifier.of(ShoulderDragonClient.MOD_ID, "textures/entity/scales.png");

    /** Куда рисовать: в очередь игрока или сразу в мир. */
    @FunctionalInterface
    public interface Sink {
        void draw(MatrixStack matrices, RenderLayer layer, BiConsumer<MatrixStack.Entry, VertexConsumer> geometry);
    }

    public static void draw(MatrixStack matrices, Sink sink, int index, DragonMesh.Pose pose, int light) {
        DragonConfig config = DragonConfig.get();
        matrices.push();
        float size = config.size * BASE_SCALE;
        matrices.scale(size, size, size);
        if (pose.happy()) {
            // радуется: подпрыгивает и крутится
            float t = DragonState.happyProgress(pose.time());
            matrices.translate(0f, -MathHelper.sin(t * MathHelper.PI) * 5f / 16f, 0f);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(t * 720f));
        }

        DragonConfig.BodyColor body = index == 0 ? config.color : config.secondColor;
        int color = body == DragonConfig.BodyColor.RAINBOW
                ? 0xFF000000 | MathHelper.hsvToRgb((pose.time() * 0.01f + index * 0.5f) % 1f, 0.65f, 1f)
                : body.argb;
        DragonMesh.Style style = new DragonMesh.Style(color, config.eyes.argb, config.hat.ordinal(),
                config.neck.ordinal(), config.glasses);

        // в модели ось y смотрит вверх, а в Minecraft здесь вниз, поэтому y меняет знак
        sink.draw(matrices, RenderLayers.entityCutoutNoCull(SCALES), (entry, buffer) ->
                DragonMesh.build((x, y, z, nx, ny, nz, u, v, argb, glow) ->
                        buffer.vertex(entry, x / 16f, -y / 16f, z / 16f)
                                .color(argb)
                                .texture(u, v)
                                .overlay(OverlayTexture.DEFAULT_UV)
                                .light(glow ? FULL_BRIGHT : light)
                                .normal(entry, nx, -ny, nz), pose, style));
        matrices.pop();
    }
}
