package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import java.util.List;
import java.util.Random;

/** Два килл-эффекта: FPV-дрон и чёрная дыра. Всё нарисовано своей геометрией и текстурами. */
public final class KillShows {
    public static final int DRONE_FLY = 26;
    public static final int DRONE_END = 130;
    public static final int HOLE_COLLAPSE = 84;
    public static final int HOLE_END = 118;
    private static final int LIGHT = 0xF000F0;

    /** Всё, что нужно знать про убитого. */
    public record Target(Vec3d pos, float width, float height, List<Cloud.Dot> body, float yaw, Vec3d from, int seed) {}

    private record View(Vector3f right, Vector3f up) {}

    private static View view() {
        var rotation = MinecraftClient.getInstance().gameRenderer.getCamera().getRotation();
        return new View(new Vector3f(1, 0, 0).rotate(rotation), new Vector3f(0, 1, 0).rotate(rotation));
    }

    private static float smooth(float t) {
        t = MathHelper.clamp(t, 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    /** Картинка, всегда повёрнутая к камере. */
    private static void billboard(VertexConsumer buffer, MatrixStack.Entry entry, View view, float x, float y, float z,
                                  float half, int color) {
        float ax = (view.right.x + view.up.x) * half, ay = (view.right.y + view.up.y) * half,
                az = (view.right.z + view.up.z) * half;
        float bx = (view.right.x - view.up.x) * half, by = (view.right.y - view.up.y) * half,
                bz = (view.right.z - view.up.z) * half;
        Shapes.textured(buffer, entry, x - ax, y - ay, z - az, 0, 1, color, LIGHT);
        Shapes.textured(buffer, entry, x + bx, y + by, z + bz, 1, 1, color, LIGHT);
        Shapes.textured(buffer, entry, x + ax, y + ay, z + az, 1, 0, color, LIGHT);
        Shapes.textured(buffer, entry, x - bx, y - by, z - bz, 0, 0, color, LIGHT);
    }

    /** Картинка, лежащая в плоскости из двух осей. */
    private static void plane(VertexConsumer buffer, MatrixStack.Entry entry, float x, float y, float z,
                              Vector3f u, Vector3f v, float half, int color) {
        float ux = u.x * half, uy = u.y * half, uz = u.z * half, vx = v.x * half, vy = v.y * half, vz = v.z * half;
        // обе стороны, чтобы кольцо было видно сверху и снизу
        Shapes.textured(buffer, entry, x - ux - vx, y - uy - vy, z - uz - vz, 0, 1, color, LIGHT);
        Shapes.textured(buffer, entry, x + ux - vx, y + uy - vy, z + uz - vz, 1, 1, color, LIGHT);
        Shapes.textured(buffer, entry, x + ux + vx, y + uy + vy, z + uz + vz, 1, 0, color, LIGHT);
        Shapes.textured(buffer, entry, x - ux + vx, y - uy + vy, z - uz + vz, 0, 0, color, LIGHT);
        Shapes.textured(buffer, entry, x - ux + vx, y - uy + vy, z - uz + vz, 0, 0, color, LIGHT);
        Shapes.textured(buffer, entry, x + ux + vx, y + uy + vy, z + uz + vz, 1, 0, color, LIGHT);
        Shapes.textured(buffer, entry, x + ux - vx, y + uy - vy, z + uz - vz, 1, 1, color, LIGHT);
        Shapes.textured(buffer, entry, x - ux - vx, y - uy - vy, z - uz - vz, 0, 1, color, LIGHT);
    }

    /** Коробка с лёгкой «тенью» по граням: сверху светлее, снизу темнее. */
    private static void box(VertexConsumer buffer, MatrixStack.Entry entry, float x0, float y0, float z0, float x1,
                            float y1, float z1, int color) {
        float[][] faces = {
                {x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1},
                {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0},
                {x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0},
                {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1},
                {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0},
                {x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1}};
        float[] shade = {0.5f, 1f, 0.8f, 0.8f, 0.68f, 0.68f};
        for (int i = 0; i < 6; i++) {
            int a = color >>> 24;
            int r = (int) (((color >> 16) & 255) * shade[i]), g = (int) (((color >> 8) & 255) * shade[i]),
                    b = (int) ((color & 255) * shade[i]);
            int shaded = a << 24 | r << 16 | g << 8 | b;
            for (int k = 0; k < 4; k++) {
                Shapes.textured(buffer, entry, faces[i][k * 3], faces[i][k * 3 + 1], faces[i][k * 3 + 2], 0.5f, 0.5f,
                        shaded, LIGHT);
            }
        }
    }

    // ---------------------------------------------------------------- дрон

    /** Точка на дуге: от тебя вверх и вниз в цель. */
    private static Vec3d path(Vec3d from, Vec3d to, float t) {
        Vec3d middle = from.add(to).multiply(0.5);
        double length = from.distanceTo(to);
        Vec3d side = new Vec3d(to.z - from.z, 0, from.x - to.x).normalize().multiply(length * 0.12);
        Vec3d control = middle.add(0, 1.6 + length * 0.16, 0).add(side);
        double u = 1 - t;
        return from.multiply(u * u).add(control.multiply(2 * u * t)).add(to.multiply(t * t));
    }

    private static float flown(float age) {
        float t = MathHelper.clamp(age / DRONE_FLY, 0f, 1f);
        return (float) Math.pow(t, 1.7);
    }

    public static void drone(WorldRenderContext context, MatrixStack matrices, Vec3d camera, Target k, float age,
                             int accent) {
        View view = view();
        MatrixStack.Entry entry = matrices.peek();
        Vec3d to = k.pos.add(0, k.height * 0.6, 0);
        long clock = System.currentTimeMillis();

        if (age < DRONE_FLY) {
            float t = flown(age);
            Vec3d at = path(k.from, to, t);
            Vec3d ahead = path(k.from, to, Math.min(1f, t + 0.02f));
            Vec3d d = ahead.subtract(at);
            if (d.lengthSquared() < 1e-6) d = to.subtract(at);
            float yaw = (float) Math.atan2(d.x, d.z);
            float pitch = (float) -Math.asin(MathHelper.clamp(d.y / d.length(), -1, 1));

            // шлейф: прошлые положения дрона, чем старше, тем меньше и прозрачнее
            VertexConsumer glow = context.consumers().getBuffer(Shapes.layer("glow"));
            for (int i = 1; i <= 16; i++) {
                float past = age - i * 0.9f;
                if (past < 0) break;
                Vec3d p = path(k.from, to, flown(past));
                float fade = 1f - i / 17f;
                billboard(glow, entry, view, (float) (p.x - camera.x), (float) (p.y - camera.y),
                        (float) (p.z - camera.z), 0.2f * fade + 0.03f, Shapes.alpha(accent, 0.55f * fade * fade));
            }

            matrices.push();
            matrices.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotation(yaw));
            matrices.multiply(RotationAxis.POSITIVE_X.rotation(pitch));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotation(age * 0.5f));
            body(context, matrices.peek(), accent, clock);
            matrices.pop();
            return;
        }

        float e = age - DRONE_FLY;
        explosion(context, entry, view, camera, k, to, e, accent);
    }

    /** Сам дрон лицом вдоль +z. Размер около 40 см. */
    private static void body(WorldRenderContext context, MatrixStack.Entry entry, int accent, long clock) {
        VertexConsumer solid = context.consumers().getBuffer(Shapes.layer());
        int dark = 0xFF1B1D23, mid = 0xFF2C303A, carbon = 0xFF111317;
        box(solid, entry, -0.07f, -0.03f, -0.13f, 0.07f, 0.03f, 0.13f, dark);
        box(solid, entry, -0.045f, 0.03f, -0.1f, 0.045f, 0.065f, 0.07f, mid);
        // яркая полоска на батарее и камера спереди
        box(solid, entry, -0.012f, 0.065f, -0.09f, 0.012f, 0.07f, 0.06f, accent);
        box(solid, entry, -0.035f, -0.02f, 0.13f, 0.035f, 0.03f, 0.165f, carbon);
        box(solid, entry, -0.018f, -0.008f, 0.165f, 0.018f, 0.022f, 0.175f, Shapes.alpha(accent, 1f));
        // хвостовой огонёк мигает
        if ((clock / 90) % 2 == 0) box(solid, entry, -0.015f, 0f, -0.15f, 0.015f, 0.025f, -0.13f, 0xFFFF3030);
        // четыре луча и моторы с винтами
        float[][] motors = {{0.17f, 0.17f}, {-0.17f, 0.17f}, {0.17f, -0.17f}, {-0.17f, -0.17f}};
        VertexConsumer blur = context.consumers().getBuffer(Shapes.layer("hole_disc"));
        Vector3f x = new Vector3f(1, 0, 0), z = new Vector3f(0, 0, 1);
        for (int i = 0; i < 4; i++) {
            float mx = motors[i][0], mz = motors[i][1];
            box(solid, entry, Math.min(0, mx) - 0.012f, -0.012f, Math.min(0, mz) - 0.012f,
                    Math.max(0, mx) + 0.012f, 0.012f, Math.max(0, mz) + 0.012f, carbon);
            box(solid, entry, mx - 0.03f, 0.012f, mz - 0.03f, mx + 0.03f, 0.05f, mz + 0.03f, mid);
            float spin = clock * 0.09f * (i % 2 == 0 ? 1 : -1);
            for (int blade = 0; blade < 2; blade++) {
                float a = spin + blade * MathHelper.HALF_PI;
                float cx = MathHelper.cos(a) * 0.11f, cz = MathHelper.sin(a) * 0.11f;
                box(solid, entry, mx - Math.abs(cx) - 0.006f, 0.055f, mz - Math.abs(cz) - 0.006f,
                        mx + Math.abs(cx) + 0.006f, 0.058f, mz + Math.abs(cz) + 0.006f, 0xE0262A33);
            }
            plane(blur, entry, mx, 0.058f, mz, x, z, 0.13f, 0x30AAB3C4);
        }
    }

    private static void explosion(WorldRenderContext context, MatrixStack.Entry entry, View view, Vec3d camera,
                                  Target k, Vec3d c, float e, int accent) {
        float cx = (float) (c.x - camera.x), cy = (float) (c.y - camera.y), cz = (float) (c.z - camera.z);
        float scale = MathHelper.clamp(k.height / 1.8f, 0.7f, 2.2f);
        VertexConsumer glow = context.consumers().getBuffer(Shapes.layer("glow"));

        // вспышка: сначала белая, потом оранжевая
        if (e < 12) {
            float f = 1f - e / 12f;
            billboard(glow, entry, view, cx, cy, cz, (0.7f + e * 0.28f) * scale,
                    Shapes.alpha(DragonMesh.mix(0xFFFF8A2A, 0xFFFFFFFF, f * f), f));
            billboard(glow, entry, view, cx, cy, cz, (0.25f + e * 0.12f) * scale, Shapes.alpha(0xFFFFFFFF, f));
        }
        // ударная волна по земле и по кругу вокруг цели
        if (e < 16) {
            float f = 1f - e / 16f;
            VertexConsumer halo = context.consumers().getBuffer(Shapes.layer("hole_halo"));
            billboard(halo, entry, view, cx, cy, cz, (0.5f + e * 0.34f) * scale, Shapes.alpha(0xFFFFD2A0, f));
            plane(halo, entry, (float) (k.pos.x - camera.x), (float) (k.pos.y - camera.y) + 0.08f,
                    (float) (k.pos.z - camera.z), new Vector3f(1, 0, 0), new Vector3f(0, 0, 1),
                    (0.4f + e * 0.42f) * scale, Shapes.alpha(accent, f * 0.9f));
        }
        // искры: летят от центра, замедляются и падают
        Random random = new Random(k.seed);
        for (int i = 0; i < 90; i++) {
            double a = random.nextDouble() * Math.PI * 2, b = random.nextDouble() * 2 - 1;
            double speed = 0.12 + random.nextDouble() * 0.38;
            float life = 22 + random.nextInt(26);
            if (e > life) continue;
            double run = speed * (1 - Math.exp(-0.16 * e)) / 0.16 * scale;
            double r = Math.sqrt(1 - b * b);
            float x = (float) (cx + Math.cos(a) * r * run), z = (float) (cz + Math.sin(a) * r * run);
            float y = (float) (cy + b * run - 0.0035 * e * e);
            float f = 1f - e / life;
            billboard(glow, entry, view, x, y, z, 0.035f + 0.05f * f,
                    Shapes.alpha(DragonMesh.mix(0xFFFF4A1E, 0xFFFFE08A, f), f));
        }
        // тело разлетается облаком частиц
        float time = MathHelper.clamp(e / (DRONE_END - DRONE_FLY), 0f, 1f);
        float burst = 1f - (float) Math.pow(1f - time, 2.6);
        float cos = MathHelper.cos(k.yaw), sin = MathHelper.sin(k.yaw);
        float ox = (float) (k.pos.x - camera.x), oy = (float) (k.pos.y - camera.y), oz = (float) (k.pos.z - camera.z);
        for (Cloud.Dot dot : k.body) {
            float alpha = time < dot.fade() * 0.6f ? 1f : 1f - (time - dot.fade() * 0.6f) / 0.4f;
            if (alpha <= 0f) continue;
            double push = burst * 4.2;
            double x = dot.x() * cos + dot.z() * sin + dot.vx() * push;
            double z = dot.z() * cos - dot.x() * sin + dot.vz() * push;
            double y = dot.y() + dot.vy() * push - time * time * 0.9;
            float half = dot.size() * (1f - 0.3f * time);
            int color = Shapes.alpha(DragonMesh.mix(0xFFFF7A2A, 0xFFFFF0D8, dot.tone() * (1f - time)), 0.9f * alpha);
            billboard(glow, entry, view, ox + (float) x, oy + (float) y, oz + (float) z, half, color);
        }
    }

    // ---------------------------------------------------------- чёрная дыра

    public static void hole(WorldRenderContext context, MatrixStack matrices, Vec3d camera, Target k, float age,
                            int accent) {
        View view = view();
        MatrixStack.Entry entry = matrices.peek();
        float middle = k.height * 0.5f;
        float cx = (float) (k.pos.x - camera.x), cy = (float) (k.pos.y - camera.y) + middle,
                cz = (float) (k.pos.z - camera.z);
        float grow = smooth(age / 14f);
        float collapse = 1f - smooth((age - HOLE_COLLAPSE) / 14f);
        float radius = MathHelper.clamp(k.height * 0.2f, 0.22f, 0.55f) * grow * collapse;
        int heat = DragonMesh.mix(accent, 0xFFFFC890, 0.55f);
        VertexConsumer glow = context.consumers().getBuffer(Shapes.layer("glow"));

        // частицы тела затягивает по спирали
        float pull = smooth((age - 6f) / 72f);
        float cos = MathHelper.cos(k.yaw), sin = MathHelper.sin(k.yaw);
        for (Cloud.Dot dot : k.body) {
            float own = MathHelper.clamp((pull - dot.fade() * 0.35f) / 0.65f, 0f, 1f);
            float k2 = (float) Math.pow(own, 1.7);
            if (k2 >= 0.985f) continue;
            double rx = dot.x() * cos + dot.z() * sin, rz = dot.z() * cos - dot.x() * sin;
            double ry = dot.y() - middle;
            double shrink = 1 - k2;
            // чем ближе к центру, тем быстрее закручивается, и всё сплющивается в диск
            double turn = k2 * 9.0 + dot.tone() * 1.5;
            double x = (rx * Math.cos(turn) - rz * Math.sin(turn)) * shrink;
            double z = (rx * Math.sin(turn) + rz * Math.cos(turn)) * shrink;
            double y = ry * shrink * (1 - 0.7 * k2) + Math.sin(age * 0.2 + dot.tone() * 20) * 0.01;
            float fade = 1f - k2 * k2;
            float half = dot.size() * (1f - 0.5f * k2) * (1f + 1.2f * k2);
            int color = Shapes.alpha(DragonMesh.mix(DragonMesh.mix(accent, 0xFFFF3A6E, 0.4f), 0xFFFFFFFF,
                    MathHelper.clamp(k2 * 1.3f + dot.tone() * 0.2f, 0f, 1f)), 0.9f * fade);
            billboard(glow, entry, view, cx + (float) x, cy + (float) y, cz + (float) z, half, color);
        }

        if (radius > 0.01f) {
            // свечение вокруг и «линза» — тонкое кольцо
            billboard(glow, entry, view, cx, cy, cz, radius * 3.4f, Shapes.alpha(heat, 0.35f * grow * collapse));
            VertexConsumer halo = context.consumers().getBuffer(Shapes.layer("hole_halo"));
            billboard(halo, entry, view, cx, cy, cz, radius * 2.35f, Shapes.alpha(0xFFFFE6C8, 0.75f * grow * collapse));

            // диск аккреции: почти горизонтальный, медленно поворачивается
            float turn = age * 0.05f;
            Vector3f u = new Vector3f(MathHelper.cos(turn), 0, MathHelper.sin(turn));
            Vector3f w = new Vector3f(-MathHelper.sin(turn), 0, MathHelper.cos(turn));
            float tilt = 0.4f;
            Vector3f v = new Vector3f(w).mul(MathHelper.cos(tilt)).add(0, MathHelper.sin(tilt), 0);
            VertexConsumer ring = context.consumers().getBuffer(Shapes.layer("hole_ring"));
            plane(ring, entry, cx, cy, cz, u, v, radius * 3.1f, Shapes.alpha(heat, collapse));
            plane(ring, entry, cx, cy, cz, u, v, radius * 2.2f, Shapes.alpha(0xFFFFFFFF, 0.7f * collapse));

            // сама дыра: чёрный круг сверху
            VertexConsumer disc = context.consumers().getBuffer(Shapes.layer("hole_disc"));
            billboard(disc, entry, view, cx, cy, cz, radius, 0xFF000000);
        }

        // в конце дыра схлопывается кольцом света
        float e = age - HOLE_COLLAPSE;
        if (e > 0 && e < 24) {
            float f = 1f - e / 24f;
            VertexConsumer halo = context.consumers().getBuffer(Shapes.layer("hole_halo"));
            billboard(halo, entry, view, cx, cy, cz, 0.4f + e * 0.2f, Shapes.alpha(0xFFFFFFFF, f));
            billboard(glow, entry, view, cx, cy, cz, 0.6f * (1f - e / 10f), Shapes.alpha(0xFFFFFFFF, Math.max(0f, 1f - e / 10f)));
        }
    }
}
