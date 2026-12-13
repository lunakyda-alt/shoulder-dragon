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

    public static int color(int index, float time) {
        DragonConfig config = DragonConfig.get();
        DragonConfig.BodyColor body = index == 0 ? config.color : config.secondColor;
        return body == DragonConfig.BodyColor.RAINBOW
                ? 0xFF000000 | MathHelper.hsvToRgb((time * 0.01f + index * 0.5f) % 1f, 0.65f, 1f)
                : body.argb;
    }

    private static DragonMesh.Style style(int index, DragonMesh.Pose pose) {
        DragonConfig config = DragonConfig.get();
        int eyes = pose.mood() == 2 ? 0xFFFF2020 : config.eyes.argb;
        return new DragonMesh.Style(color(index, pose.time()), eyes, config.hat.ordinal(),
                config.neck.ordinal(), config.glasses);
    }

    public static RenderLayer layer() {
        return RenderLayers.entityCutoutNoCull(SCALES);
    }

    /** Приёмник вершин в мировых координатах (ось y вверх, единицы модели в пикселях). */
    public static DragonMesh.Out worldOut(MatrixStack.Entry entry, VertexConsumer buffer, int light) {
        return (x, y, z, nx, ny, nz, u, v, argb, glow) -> buffer.vertex(entry, x / 16f, y / 16f, z / 16f)
                .color(argb)
                .texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(glow ? FULL_BRIGHT : light)
                .normal(entry, nx, ny, nz);
    }

    /** Дракончик в мире. matrices: начало координат у лап, поворот уже сделан. */
    public static void world(MatrixStack matrices, VertexConsumer buffer, DragonMesh.Pose pose, int light) {
        float size = DragonConfig.get().size * BASE_SCALE;
        matrices.push();
        matrices.scale(size, size, size);
        DragonMesh.build(worldOut(matrices.peek(), buffer, light), pose, style(0, pose));
        matrices.pop();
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

        DragonMesh.Style style = style(index, pose);

        // в модели ось y смотрит вверх, а в Minecraft здесь вниз, поэтому y меняет знак
        sink.draw(matrices, layer(), (entry, buffer) ->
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
