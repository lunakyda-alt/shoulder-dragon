package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.util.List;


/** Метка на цели. Рисуется с учётом глубины, поэтому сквозь стены не видна. */
public final class TargetEsp {
    public static void render(WorldRenderContext context) {
        DragonConfig config = DragonConfig.get();
        LivingEntity target = Targets.get();
        if (!config.targetEsp || target == null || target.isInvisible()) return;

        MinecraftClient client = MinecraftClient.getInstance();
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        float time = (client.player.age + tickDelta) / 20f; // секунды
        Vec3d camera = context.worldState().cameraRenderState.pos;
        Vec3d pos = target.getLerpedPos(tickDelta);
        MatrixStack matrices = context.matrices();
        int color = config.accentColor();
        // при получении урона метка краснеет
        if (target.hurtTime > 0) color = 0xFFFF4040;
        float width = target.getWidth();
        float height = target.getHeight();

        matrices.push();
        matrices.translate(pos.x - camera.x, pos.y - camera.y, pos.z - camera.z);
        switch (config.marker) {
            case RING -> glow(context, matrices, Marks.ring(time, width, height), color);
            case HELIX -> glow(context, matrices, Marks.helix(time, width, height), color);
            case ORBIT -> glow(context, matrices, Marks.orbit(time, width, height), color);
            case EMBERS -> glow(context, matrices, Marks.embers(time, width, height), color);
            case PULSE -> glow(context, matrices, Marks.pulse(time, width, height), color);
            case SQUARE -> {
                // квадрат чуть ближе к камере, чтобы не застревал внутри модели
                Vec3d toCamera = camera.subtract(pos.add(0, height / 2, 0)).normalize().multiply(width * 0.8);
                matrices.translate(toCamera.x, height / 2 + toCamera.y, toCamera.z);
                matrices.multiply(client.gameRenderer.getCamera().getRotation());
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(MathHelper.sin(time * 1.6f) * 180f));
                square(context.consumers().getBuffer(Shapes.layer()), matrices.peek(),
                        0.45f + MathHelper.sin(time * 4f) * 0.04f, color);
            }
            case SOULS -> {
                VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer());
                for (int i = 0; i < 3; i++) {
                    for (int k = 0; k < 14; k++) {
                        float t = time * 3f - k * 0.09f + i * MathHelper.TAU / 3f;
                        float radius = width * 0.85f;
                        matrices.push();
                        matrices.translate(MathHelper.cos(t) * radius,
                                height * (0.5f + 0.35f * MathHelper.sin(t * 0.7f + i * 2f)),
                                MathHelper.sin(t) * radius);
                        matrices.multiply(client.gameRenderer.getCamera().getRotation());
                        float fade = 1f - k / 14f;
                        Shapes.ring(buffer, matrices.peek(), 0f, 0.09f * fade + 0.01f, true, Shapes.alpha(color, fade));
                        matrices.pop();
                    }
                }
            }
        }
        matrices.pop();
    }

    /** Светящиеся точки, каждая повёрнута к камере. */
    private static void glow(WorldRenderContext context, MatrixStack matrices, List<Marks.Dot> dots, int color) {
        var view = MinecraftClient.getInstance().gameRenderer.getCamera().getRotation();
        VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer("glow"));
        for (Marks.Dot dot : dots) {
            matrices.push();
            matrices.translate(dot.x(), dot.y(), dot.z());
            matrices.multiply(view);
            Shapes.sprite(buffer, matrices.peek(), dot.size(),
                    Shapes.alpha(DragonMesh.mix(color, 0xFFFFFFFF, dot.white()), dot.alpha()));
            matrices.pop();
        }
    }

    /** Четыре уголка квадрата. */
    private static void square(VertexConsumer buffer, MatrixStack.Entry entry, float half, int color) {
        float len = half * 0.55f;
        float thick = 0.05f;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                float x = sx * half, y = sy * half;
                Shapes.box(buffer, entry, Math.min(x, x - sx * len), Math.min(y, y - sy * thick), 0f,
                        Math.max(x, x - sx * len), Math.max(y, y - sy * thick), 0.005f, color);
                Shapes.box(buffer, entry, Math.min(x, x - sx * thick), Math.min(y - sy * thick, y - sy * len), 0f,
                        Math.max(x, x - sx * thick), Math.max(y - sy * thick, y - sy * len), 0.005f, color);
            }
        }
    }
}
