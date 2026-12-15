package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.List;

/** Свои круглые снеговики вокруг. Это картинка только у тебя: сквозь них можно пройти. */
public final class Snowmen {
    private static final Identifier WHITE =
            Identifier.of(ShoulderDragonClient.MOD_ID, "textures/entity/white.png");
    private static final int CELL = 22;
    private static final int RANGE = 3;

    private record Spot(double x, double y, double z, float yaw) {}

    /** Вершина готовой модели: место, нормаль, цвет. */
    private record Point(float x, float y, float z, float nx, float ny, float nz, int color) {}

    private static final List<Spot> SPOTS = new ArrayList<>();
    private static final List<Point> MODEL = build();
    private static int ticks;

    public static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        DragonConfig config = DragonConfig.get();
        if (player == null || client.world == null || !config.ambience || !config.snowmen) {
            SPOTS.clear();
            return;
        }
        if (ticks++ % 40 != 0 && !SPOTS.isEmpty()) return;
        SPOTS.clear();
        int cx = Math.floorDiv(player.getBlockX(), CELL), cz = Math.floorDiv(player.getBlockZ(), CELL);
        for (int i = cx - RANGE; i <= cx + RANGE; i++) {
            for (int j = cz - RANGE; j <= cz + RANGE; j++) {
                // место зависит только от координат, поэтому снеговики не прыгают
                long seed = i * 341873128712L + j * 132897987541L;
                if (hash(seed, 1) > 0.5f) continue;
                int x = i * CELL + 3 + (int) (hash(seed, 2) * (CELL - 6));
                int z = j * CELL + 3 + (int) (hash(seed, 3) * (CELL - 6));
                int y = client.world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
                BlockPos ground = new BlockPos(x, y - 1, z);
                if (Math.abs(y - player.getY()) > 24 || !client.world.getBlockState(ground).isOpaqueFullCube()
                        || !client.world.getBlockState(ground.up()).getFluidState().isEmpty()) {
                    continue;
                }
                // куда смотрит, зависит только от места: у каждого своё направление, на тебя не поворачивается
                SPOTS.add(new Spot(x + 0.5, y + (config.snowCover ? 0.1 : 0.0), z + 0.5,
                        hash(seed, 4) * MathHelper.TAU));
            }
        }
    }

    public static void render(WorldRenderContext context) {
        DragonConfig config = DragonConfig.get();
        MinecraftClient client = MinecraftClient.getInstance();
        if (SPOTS.isEmpty() || !config.ambience || !config.snowmen || client.world == null) return;
        Vec3d camera = context.worldState().cameraRenderState.pos;
        MatrixStack matrices = context.matrices();
        VertexConsumer buffer = context.consumers().getBuffer(RenderLayers.entitySolid(WHITE));
        for (Spot s : SPOTS) {
            int light = WorldRenderer.getLightmapCoordinates(client.world, BlockPos.ofFloored(s.x(), s.y() + 1, s.z()));
            matrices.push();
            matrices.translate(s.x() - camera.x, s.y() - camera.y, s.z() - camera.z);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotation(s.yaw()));
            MatrixStack.Entry entry = matrices.peek();
            for (Point p : MODEL) {
                buffer.vertex(entry, p.x, p.y, p.z).color(p.color).texture(0.5f, 0.5f)
                        .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry, p.nx, p.ny, p.nz);
            }
            matrices.pop();
        }
    }

    // ---------- модель (лицом в сторону +z) ----------

    private static List<Point> build() {
        List<Point> m = new ArrayList<>();
        int snow = 0xFFF6F9FF, coal = 0xFF22242C, red = 0xFFD8343F, carrot = 0xFFFF8A2A, wood = 0xFF6B4A30;
        ball(m, 0, 0.36f, 0, 0.44f, 14, 20, snow);
        ball(m, 0, 0.94f, 0, 0.31f, 12, 18, snow);
        ball(m, 0, 1.38f, 0, 0.23f, 12, 18, snow);
        for (int side = -1; side <= 1; side += 2) {
            ball(m, side * 0.085f, 1.44f, 0.205f, 0.033f, 6, 8, coal);
            // руки-веточки с пальцами
            tube(m, side * 0.27f, 0.98f, 0, side * 0.68f, 1.16f, 0.04f, 0.028f, 0.018f, wood);
            tube(m, side * 0.56f, 1.11f, 0.03f, side * 0.64f, 1.27f, 0.08f, 0.016f, 0.008f, wood);
            tube(m, side * 0.6f, 1.125f, 0.035f, side * 0.73f, 1.08f, 0.09f, 0.016f, 0.008f, wood);
        }
        tube(m, 0, 1.38f, 0.2f, 0, 1.36f, 0.46f, 0.045f, 0.004f, carrot);
        for (int i = -2; i <= 2; i++) {
            ball(m, i * 0.045f, 1.29f + i * i * 0.012f, 0.205f - Math.abs(i) * 0.008f, 0.017f, 4, 6, coal);
        }
        for (float y : new float[] {1.02f, 0.9f, 0.78f}) {
            ball(m, 0, y, 0.305f - Math.abs(y - 0.94f) * 0.2f, 0.033f, 6, 8, coal);
        }
        // шарф и его конец
        tube(m, 0, 1.13f, 0, 0, 1.22f, 0, 0.215f, 0.19f, red);
        tube(m, 0.11f, 1.18f, 0.18f, 0.17f, 0.86f, 0.33f, 0.052f, 0.064f, red);
        // цилиндр с полями и лентой
        tube(m, 0, 1.56f, 0, 0, 1.59f, 0, 0.25f, 0.25f, coal);
        tube(m, 0, 1.59f, 0, 0, 1.65f, 0, 0.165f, 0.165f, red);
        tube(m, 0, 1.65f, 0, 0, 1.86f, 0, 0.16f, 0.17f, coal);
        return m;
    }

    private static void ball(List<Point> m, float cx, float cy, float cz, float r, int rows, int columns, int color) {
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < columns; j++) {
                float[][] n = new float[4][];
                int[][] at = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
                for (int k = 0; k < 4; k++) {
                    double a = Math.PI * at[k][0] / rows, b = Math.PI * 2 * at[k][1] / columns;
                    n[k] = new float[] {(float) (Math.sin(a) * Math.cos(b)), (float) Math.cos(a),
                            (float) (Math.sin(a) * Math.sin(b))};
                }
                Point[] q = new Point[4];
                for (int k = 0; k < 4; k++) {
                    q[k] = new Point(cx + n[k][0] * r, cy + n[k][1] * r, cz + n[k][2] * r,
                            n[k][0], n[k][1], n[k][2], color);
                }
                face(m, q);
            }
        }
    }

    /** Труба (или конус) между двумя точками, с крышками на концах. */
    private static void tube(List<Point> m, float x0, float y0, float z0, float x1, float y1, float z1,
                             float r0, float r1, int color) {
        Vec3d axis = new Vec3d(x1 - x0, y1 - y0, z1 - z0).normalize();
        Vec3d side = axis.crossProduct(Math.abs(axis.y) > 0.9 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0)).normalize();
        Vec3d other = axis.crossProduct(side);
        int parts = 14;
        for (int i = 0; i < parts; i++) {
            Vec3d a = side.multiply(Math.cos(Math.PI * 2 * i / parts))
                    .add(other.multiply(Math.sin(Math.PI * 2 * i / parts)));
            Vec3d b = side.multiply(Math.cos(Math.PI * 2 * (i + 1) / parts))
                    .add(other.multiply(Math.sin(Math.PI * 2 * (i + 1) / parts)));
            face(m, new Point[] {rim(x0, y0, z0, a, r0, a, color), rim(x1, y1, z1, a, r1, a, color),
                    rim(x1, y1, z1, b, r1, b, color), rim(x0, y0, z0, b, r0, b, color)});
            Vec3d down = axis.negate();
            face(m, new Point[] {rim(x0, y0, z0, a, 0, down, color), rim(x0, y0, z0, a, r0, down, color),
                    rim(x0, y0, z0, b, r0, down, color), rim(x0, y0, z0, b, 0, down, color)});
            face(m, new Point[] {rim(x1, y1, z1, a, 0, axis, color), rim(x1, y1, z1, a, r1, axis, color),
                    rim(x1, y1, z1, b, r1, axis, color), rim(x1, y1, z1, b, 0, axis, color)});
        }
    }

    private static Point rim(float x, float y, float z, Vec3d out, float r, Vec3d normal, int color) {
        return new Point((float) (x + out.x * r), (float) (y + out.y * r), (float) (z + out.z * r),
                (float) normal.x, (float) normal.y, (float) normal.z, color);
    }

    /** Добавляет грань, сама выбирая порядок вершин так, чтобы она смотрела наружу. */
    private static void face(List<Point> m, Point[] q) {
        float ax = q[2].x - q[0].x, ay = q[2].y - q[0].y, az = q[2].z - q[0].z;
        float bx = q[3].x - q[1].x, by = q[3].y - q[1].y, bz = q[3].z - q[1].z;
        float nx = q[0].nx + q[1].nx + q[2].nx + q[3].nx;
        float ny = q[0].ny + q[1].ny + q[2].ny + q[3].ny;
        float nz = q[0].nz + q[1].nz + q[2].nz + q[3].nz;
        boolean outward = (ay * bz - az * by) * nx + (az * bx - ax * bz) * ny + (ax * by - ay * bx) * nz >= 0;
        for (int i = 0; i < 4; i++) m.add(q[outward ? i : 3 - i]);
    }

    private static float hash(long seed, int n) {
        long h = (seed + n * 0x9E3779B97F4A7C15L) * 0xBF58476D1CE4E5B9L;
        return ((h ^ h >>> 31) >>> 40) / (float) (1 << 24);
    }
}
