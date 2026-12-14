package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/** Метка на цели. Рисуется с учётом глубины, поэтому сквозь стены не видна. */
public final class TargetEsp {
    private static final int PARTS = 48;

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
        VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer());
        int color = config.accentColor();
        // при получении урона метка краснеет
        if (target.hurtTime > 0) color = 0xFFFF4040;
        float width = target.getWidth();
        float height = target.getHeight();

        matrices.push();
        matrices.translate(pos.x - camera.x, pos.y - camera.y, pos.z - camera.z);
        switch (config.marker) {
            case LIGHTNING -> lightning(context, matrices.peek(), camera.subtract(pos), width, height, time, color);
            case SCAN -> scan(buffer, matrices.peek(), width, height, time, color);
            case SQUARE -> {
                // квадрат чуть ближе к камере, чтобы не застревал внутри модели
                Vec3d toCamera = camera.subtract(pos.add(0, height / 2, 0)).normalize().multiply(width * 0.8);
                matrices.translate(toCamera.x, height / 2 + toCamera.y, toCamera.z);
                matrices.multiply(client.gameRenderer.getCamera().getRotation());
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(MathHelper.sin(time * 1.6f) * 180f));
                square(buffer, matrices.peek(), 0.45f + MathHelper.sin(time * 4f) * 0.04f, color);
            }
            case SOULS -> {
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

    /** Молнии вокруг цели: цветной свет складывается с картинкой, сердцевина белая. */
    private static void lightning(WorldRenderContext context, MatrixStack.Entry entry, Vec3d camera, float width,
                                  float height, float time, int color) {
        List<Bolts.Bolt> bolts = Bolts.make(time, width, height);
        int glow = DragonMesh.mix(color, 0xFF6E46FF, 0.55f);

        VertexConsumer core = context.consumers().getBuffer(Shapes.layer());
        for (Bolts.Bolt bolt : bolts) {
            ribbon(core, entry, camera, bolt, 0.026f, Shapes.alpha(glow, 0.55f * bolt.alpha()), 0);
            ribbon(core, entry, camera, bolt, 0.009f, Shapes.alpha(0xFFF6F2FF, bolt.alpha()), 0.004);
        }
        VertexConsumer light = context.consumers().getBuffer(RenderLayers.lightning());
        for (Bolts.Bolt bolt : bolts) {
            flat(light, entry, camera, bolt, 0.075f, Shapes.alpha(glow, 0.2f * bolt.alpha()));
            flat(light, entry, camera, bolt, 0.032f, Shapes.alpha(glow, 0.45f * bolt.alpha()));
        }
    }

    /** Лента вдоль ломаной, повёрнутая к камере. */
    private static void ribbon(VertexConsumer buffer, MatrixStack.Entry entry, Vec3d camera, Bolts.Bolt bolt,
                               float width, int color, double lift) {
        List<double[]> points = bolt.points();
        for (int i = 0; i + 1 < points.size(); i++) {
            Vec3d a = new Vec3d(points.get(i)[0], points.get(i)[1], points.get(i)[2]);
            Vec3d b = new Vec3d(points.get(i + 1)[0], points.get(i + 1)[1], points.get(i + 1)[2]);
            Vec3d toCamera = camera.subtract(a).normalize();
            Vec3d side = b.subtract(a).crossProduct(toCamera).normalize().multiply(width * bolt.scale());
            Vec3d toward = toCamera.multiply(lift);
            point(buffer, entry, a.add(side).add(toward), color);
            point(buffer, entry, a.subtract(side).add(toward), color);
            point(buffer, entry, b.subtract(side).add(toward), color);
            point(buffer, entry, b.add(side).add(toward), color);
        }
    }

    /** То же для слоя свечения: у него только позиция и цвет. */
    private static void flat(VertexConsumer buffer, MatrixStack.Entry entry, Vec3d camera, Bolts.Bolt bolt,
                             float width, int color) {
        List<double[]> points = bolt.points();
        for (int i = 0; i + 1 < points.size(); i++) {
            Vec3d a = new Vec3d(points.get(i)[0], points.get(i)[1], points.get(i)[2]);
            Vec3d b = new Vec3d(points.get(i + 1)[0], points.get(i + 1)[1], points.get(i + 1)[2]);
            Vec3d side = b.subtract(a).crossProduct(camera.subtract(a)).normalize().multiply(width * bolt.scale());
            for (Vec3d p : new Vec3d[] {a.add(side), a.subtract(side), b.subtract(side), b.add(side)}) {
                buffer.vertex(entry, (float) p.x, (float) p.y, (float) p.z).color(color);
            }
        }
    }

    private static void point(VertexConsumer buffer, MatrixStack.Entry entry, Vec3d p, int color) {
        Shapes.vertex(buffer, entry, (float) p.x, (float) p.y, (float) p.z, color);
    }

    /** Волнистое кольцо ездит вверх и вниз и оставляет за собой гаснущий шлейф. */
    private static void scan(VertexConsumer buffer, MatrixStack.Entry entry, float width, float height,
                             float time, int color) {
        float phase = time * 2.4f;
        float level = height * (0.5f - 0.5f * MathHelper.cos(phase));
        float speed = MathHelper.sin(phase); // знак: направление движения
        float radius = width * 0.75f + 0.1f;
        int hot = DragonMesh.mix(color, 0xFFFFFFFF, 0.65f);

        for (int i = 0; i < PARTS; i++) {
            float a = MathHelper.TAU * i / PARTS;
            float b = MathHelper.TAU * (i + 1) / PARTS;
            float ya = level + wave(a, time);
            float yb = level + wave(b, time);
            float tail = -speed * 0.45f;
            band(buffer, entry, radius, a, b, ya, yb, ya + tail, yb + tail,
                    Shapes.alpha(color, 0.65f), Shapes.alpha(color, 0.11f));
            band(buffer, entry, radius + 0.004f, a, b, ya - 0.022f, yb - 0.022f, ya + 0.022f, yb + 0.022f, hot, hot);
        }
    }

    private static float wave(float angle, float time) {
        return 0.025f * (MathHelper.sin(angle * 3f + time * 2.6f) + 0.45f * MathHelper.sin(angle * 5f - time * 3.4f));
    }

    private static void band(VertexConsumer buffer, MatrixStack.Entry entry, float r, float a, float b,
                             float fromA, float fromB, float toA, float toB, int from, int to) {
        float ax = MathHelper.cos(a) * r, az = MathHelper.sin(a) * r;
        float bx = MathHelper.cos(b) * r, bz = MathHelper.sin(b) * r;
        Shapes.vertex(buffer, entry, ax, fromA, az, from);
        Shapes.vertex(buffer, entry, bx, fromB, bz, from);
        Shapes.vertex(buffer, entry, bx, toB, bz, to);
        Shapes.vertex(buffer, entry, ax, toA, az, to);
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
