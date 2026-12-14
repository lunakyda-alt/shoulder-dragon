package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Эффект удара: искры разлетаются из цели и быстро гаснут. */
public final class HitFx {
    private static final long LIFE = 450;

    private record Burst(Vec3d pos, long born, long seed) {}

    private static final List<Burst> BURSTS = new ArrayList<>();

    public static void add(LivingEntity target) {
        if (!DragonConfig.get().hitEffect) return;
        if (BURSTS.size() >= 6) BURSTS.remove(0);
        long now = System.currentTimeMillis();
        BURSTS.add(new Burst(new Vec3d(target.getX(), target.getY() + target.getHeight() * 0.65, target.getZ()),
                now, now * 31 + target.getId()));
    }

    public static void render(WorldRenderContext context) {
        long now = System.currentTimeMillis();
        BURSTS.removeIf(b -> now - b.born() > LIFE);
        if (BURSTS.isEmpty()) return;
        MinecraftClient client = MinecraftClient.getInstance();
        var view = client.gameRenderer.getCamera().getRotation();
        Vec3d camera = context.worldState().cameraRenderState.pos;
        MatrixStack matrices = context.matrices();
        VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer("glow"));
        int accent = DragonConfig.get().accentColor();

        for (Burst burst : BURSTS) {
            float t = (now - burst.born()) / (float) LIFE;
            float go = 1f - (1f - t) * (1f - t);
            Random random = new Random(burst.seed());
            for (int i = 0; i < 36; i++) {
                double x = random.nextGaussian(), y = random.nextGaussian(), z = random.nextGaussian();
                double length = Math.sqrt(x * x + y * y + z * z) + 1e-4;
                double reach = (0.5 + random.nextDouble() * 0.8) / length;
                // искра с коротким хвостом
                for (int k = 0; k < 3; k++) {
                    double at = reach * Math.max(0, go - k * 0.07);
                    matrices.push();
                    matrices.translate(burst.pos().x + x * at - camera.x,
                            burst.pos().y + y * at - t * t * 0.5 - camera.y,
                            burst.pos().z + z * at - camera.z);
                    matrices.multiply(view);
                    Shapes.sprite(buffer, matrices.peek(), 0.06f * (1f - t) + 0.012f - k * 0.008f,
                            Shapes.alpha(DragonMesh.mix(accent, 0xFFFFFFFF, 0.6f - k * 0.25f),
                                    (1f - t) * (1f - k * 0.3f)));
                    matrices.pop();
                }
            }
        }
    }
}
