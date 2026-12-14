package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/** Зимние украшения: северное сияние, гирлянды на деревьях и сосульки. */
public final class Festive {
    private record Light(double x, double y, double z, int color, float phase) {}

    private record Icicle(double x, double y, double z, float length) {}

    private static final int[] BULBS = {0xFFFF4B55, 0xFFFFC53D, 0xFF4CE07A, 0xFF4DA8FF, 0xFFE56BFF};
    private static final List<Light> LIGHTS = new ArrayList<>();
    private static final List<Icicle> ICICLES = new ArrayList<>();

    public static void clear() {
        LIGHTS.clear();
        ICICLES.clear();
    }

    /** tops: места над верхними блоками, ближние идут первыми. */
    public static void decorate(World world, List<BlockPos> tops) {
        clear();
        DragonConfig config = DragonConfig.get();
        for (BlockPos above : tops) {
            BlockPos block = above.down();
            boolean leaves = world.getBlockState(block).isIn(BlockTags.LEAVES);
            boolean hangs = world.getBlockState(block.down()).isAir();
            if (!leaves && !hangs) continue;
            long seed = block.asLong();
            int side = 0;
            for (Direction d : Direction.Type.HORIZONTAL) {
                side++;
                if (!world.getBlockState(block.offset(d)).isAir()) continue;
                double cx = block.getX() + 0.5, cz = block.getZ() + 0.5;
                if (config.lights && leaves && LIGHTS.size() < 220 && hash(seed, side) < 0.6f) {
                    float along = hash(seed, side + 10) - 0.5f;
                    LIGHTS.add(new Light(cx + d.getOffsetX() * 0.54 + d.getOffsetZ() * along,
                            block.getY() + 0.15 + 0.7 * hash(seed, side + 20),
                            cz + d.getOffsetZ() * 0.54 + d.getOffsetX() * along,
                            BULBS[(int) (hash(seed, side + 30) * BULBS.length) % BULBS.length],
                            hash(seed, side + 40) * MathHelper.TAU));
                }
                if (config.icicles && hangs) {
                    // три сосульки разной длины вдоль открытого края
                    for (int i = 0; i < 3 && ICICLES.size() < 260; i++) {
                        if (hash(seed, side * 7 + i) < 0.35f) continue;
                        double along = (i - 1) * 0.3 + (hash(seed, side + 50 + i) - 0.5) * 0.15;
                        ICICLES.add(new Icicle(cx + d.getOffsetX() * 0.43 + d.getOffsetZ() * along, block.getY(),
                                cz + d.getOffsetZ() * 0.43 + d.getOffsetX() * along,
                                0.12f + 0.38f * hash(seed, side + 60 + i) * hash(seed, side + 70 + i)));
                    }
                }
            }
        }
    }

    private static float hash(long seed, int n) {
        long h = (seed + n * 0x9E3779B97F4A7C15L) * 0xBF58476D1CE4E5B9L;
        return ((h ^ h >>> 31) >>> 40) / (float) (1 << 24);
    }

    public static void render(WorldRenderContext context, float time) {
        DragonConfig config = DragonConfig.get();
        Vec3d camera = context.worldState().cameraRenderState.pos;
        MatrixStack matrices = context.matrices();
        if (config.aurora) aurora(context, matrices, time);

        if (config.icicles && !ICICLES.isEmpty()) {
            VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer());
            MatrixStack.Entry entry = matrices.peek();
            for (Icicle c : ICICLES) {
                float x = (float) (c.x() - camera.x), y = (float) (c.y() - camera.y), z = (float) (c.z() - camera.z);
                if (x * x + z * z > 400) continue;
                icicle(buffer, entry, x, y, z, c.length());
            }
        }

        if (config.lights && !LIGHTS.isEmpty()) {
            VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer("flake"));
            MatrixStack.Entry entry = matrices.peek();
            Shapes.Facing facing = new Shapes.Facing();
            for (Light l : LIGHTS) {
                float x = (float) (l.x() - camera.x), y = (float) (l.y() - camera.y), z = (float) (l.z() - camera.z);
                float glow = 0.65f + 0.35f * MathHelper.sin(time * 0.12f + l.phase());
                facing.sprite(buffer, entry, x, y, z, 0.2f, 0, Shapes.alpha(l.color(), 0.55f * glow));
                facing.sprite(buffer, entry, x, y, z, 0.075f, 0,
                        DragonMesh.mix(l.color(), 0xFFFFFFFF, 0.45f * glow));
            }
        }
    }

    /** Четырёхгранная сосулька остриём вниз. */
    private static void icicle(VertexConsumer buffer, MatrixStack.Entry entry, float x, float y, float z,
                               float length) {
        float r = 0.025f + length * 0.07f;
        float[][] corner = {{-r, -r}, {-r, r}, {r, r}, {r, -r}};
        for (int i = 0; i < 4; i++) {
            float[] a = corner[i], b = corner[(i + 1) % 4];
            int top = i % 2 == 0 ? 0xE6D6EEFF : 0xE6B4D8FA;
            Shapes.vertex(buffer, entry, x + a[0], y, z + a[1], top);
            Shapes.vertex(buffer, entry, x, y - length, z, 0xB0FFFFFF);
            Shapes.vertex(buffer, entry, x, y - length, z, 0xB0FFFFFF);
            Shapes.vertex(buffer, entry, x + b[0], y, z + b[1], top);
        }
    }

    /** Три волнистые ленты высоко в небе вокруг игрока; ночью яркие, днём еле видны. */
    private static void aurora(WorldRenderContext context, MatrixStack matrices, float time) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return;
        long day = client.world.getTimeOfDay() % 24000;
        float night = MathHelper.clamp(Math.min(day - 12000, 23500 - day) / 1500f, 0f, 1f);
        float strength = 0.2f + 0.75f * night;

        VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer("aurora"));
        MatrixStack.Entry entry = matrices.peek();
        int parts = 40;
        for (int band = 0; band < 3; band++) {
            float from = band * 2.1f + 0.3f;
            float span = 2.4f - band * 0.3f;
            int low = band == 1 ? 0xFF3DFFD2 : 0xFF4DFF8A;
            int high = band == 2 ? 0xFF4D8CFF : 0xFFB45CFF;
            for (int i = 0; i < parts; i++) {
                for (int end = 0; end < 4; end++) {
                    // порядок вершин: низ слева, низ справа, верх справа, верх слева
                    int k = end == 1 || end == 2 ? i + 1 : i;
                    boolean upper = end >= 2;
                    float part = k / (float) parts;
                    float a = from + part * span;
                    float wave = MathHelper.sin(a * 5f + time * 0.012f + band) * 7f
                            + MathHelper.sin(a * 11f - time * 0.02f) * 3f;
                    float radius = 78f + wave + band * 5f;
                    float bottom = 30f + band * 7f + MathHelper.sin(a * 3f + time * 0.009f + band * 2f) * 6f;
                    float y = upper ? bottom + 30f : bottom;
                    // края ленты плавно тают
                    float fade = strength * MathHelper.clamp(Math.min(part, 1f - part) * 4f, 0f, 1f);
                    Shapes.textured(buffer, entry, MathHelper.cos(a) * radius, y, MathHelper.sin(a) * radius,
                            part * 3f + time * 0.0015f + band * 0.37f, upper ? 0f : 1f,
                            Shapes.alpha(upper ? high : low, fade), 0xF000F0);
                }
            }
        }
    }
}
