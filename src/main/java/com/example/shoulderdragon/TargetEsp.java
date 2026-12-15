package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;

/** Метка на цели. Рисуется с учётом глубины, поэтому сквозь стены не видна. */
public final class TargetEsp {
    /** Плавное появление и исчезновение, мс. */
    private static final float FADE = 260f;
    private static final int TRAIL = 64;

    private static LivingEntity shown;
    private static float visible;
    private static long last;
    // прошлые положения «якоря» призраков: хвост тянется по пути, который они пролетели
    private static final Vec3d[] PATH = new Vec3d[TRAIL];
    private static final long[] PATH_TIME = new long[TRAIL];
    private static int cursor;
    private static Vec3d anchor;

    /** Всё, что нужно одному кадру. */
    private record Frame(MatrixStack.Entry entry, Shapes.Facing facing, Vec3d camera, Vec3d pos, float width,
                         float height, float time, float alpha, float size, float hurt, int color) {}

    public static void render(WorldRenderContext context) {
        DragonConfig config = DragonConfig.get();
        long now = System.currentTimeMillis();
        float step = Math.min(100, now - last);
        last = now;
        LivingEntity target = config.targetEsp ? Targets.get() : null;
        if (target != null && target.isInvisible()) target = null;
        if (target != null) {
            if (target != shown) visible = Math.min(visible, 0.4f);
            shown = target;
            visible = Math.min(1f, visible + step / FADE);
        } else {
            visible = Math.max(0f, visible - step / FADE);
        }
        if (visible <= 0f || shown == null || !config.targetEsp || shown.isRemoved()) {
            shown = null;
            anchor = null;
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        float time = (now % 3_600_000L) / 1000f * config.espSpeed / 100f;
        float hurt = Math.max(0, shown.hurtTime - tickDelta) / 10f;
        int color = DragonMesh.mix(config.accentColor(), 0xFFFF4040, MathHelper.clamp(hurt, 0f, 1f));
        Frame f = new Frame(context.matrices().peek(), new Shapes.Facing(), context.worldState().cameraRenderState.pos,
                shown.getLerpedPos(tickDelta), shown.getWidth(), shown.getHeight(), time, visible,
                config.espSize / 100f, hurt, color);

        switch (config.marker) {
            case MARKER -> marker(context, f, "esp_" + config.markerStyle.name().toLowerCase(Locale.ROOT));
            case RING -> ring(context.consumers().getBuffer(Shapes.layer()), f);
            case GHOSTS -> ghosts(context.consumers().getBuffer(Shapes.layer("glow")), f, now, step);
            case STARS -> stars(context, f, "esp_" + config.espShape.name().toLowerCase(Locale.ROOT));
            case BLOOM -> bloom(context.consumers().getBuffer(Shapes.layer("glow")), f);
        }
    }

    private static void sprite(VertexConsumer buffer, Frame f, double x, double y, double z, float half, float turn,
                               int color) {
        f.facing().sprite(buffer, f.entry(), (float) (x - f.camera().x), (float) (y - f.camera().y),
                (float) (z - f.camera().z), half, turn, color);
    }

    /** Большой значок по центру цели, качается из стороны в сторону. */
    private static void marker(WorldRenderContext context, Frame f, String texture) {
        Vec3d center = f.pos().add(0, f.height() * 0.55, 0);
        // чуть ближе к камере, чтобы не застревал внутри модели
        Vec3d at = center.add(f.camera().subtract(center).normalize().multiply(f.width() * 0.9));
        float turn = MathHelper.sin(f.time() * 1.3f) * MathHelper.PI;
        float pop = 1f + (1f - f.alpha()) * 0.9f;
        float half = 0.55f * f.size() * pop * (1f + 0.07f * MathHelper.sin(f.time() * 4f)) * (1f + 0.2f * f.hurt());
        VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer(texture));
        sprite(buffer, f, at.x, at.y, at.z, half, turn, Shapes.alpha(f.color(), f.alpha()));
    }

    /** Кольцо ездит вверх и вниз, за ним тянется тающая лента. */
    private static void ring(VertexConsumer buffer, Frame f) {
        float phase = f.time() * 2.6f;
        float lead = f.height() * (0.5f - 0.5f * MathHelper.cos(phase));
        float tail = f.height() * (0.5f - 0.5f * MathHelper.cos(phase - 0.55f));
        float radius = (f.width() * 0.8f + 0.06f) * f.size() * (1f + 0.15f * f.hurt());
        Vec3d c = f.pos().subtract(f.camera());
        int parts = 64;
        for (int i = 0; i < parts; i++) {
            float a = MathHelper.TAU * i / parts, b = MathHelper.TAU * (i + 1) / parts;
            float ax = (float) c.x + MathHelper.cos(a) * radius, az = (float) c.z + MathHelper.sin(a) * radius;
            float bx = (float) c.x + MathHelper.cos(b) * radius, bz = (float) c.z + MathHelper.sin(b) * radius;
            float y = (float) c.y;
            int bright = Shapes.alpha(DragonMesh.mix(f.color(), 0xFFFFFFFF, 0.25f + 0.25f * MathHelper.sin(a + phase)),
                    f.alpha());
            int soft = Shapes.alpha(f.color(), 0.55f * f.alpha());
            int gone = Shapes.alpha(f.color(), 0f);
            band(buffer, f, ax, az, bx, bz, y + lead, y + tail, soft, gone);
            band(buffer, f, ax, az, bx, bz, y + lead + 0.02f, y + lead - 0.02f, bright, bright);
        }
    }

    /** Кусок стенки кольца, видимый с обеих сторон. */
    private static void band(VertexConsumer buffer, Frame f, float ax, float az, float bx, float bz,
                             float top, float bottom, int topColor, int bottomColor) {
        Shapes.vertex(buffer, f.entry(), ax, top, az, topColor);
        Shapes.vertex(buffer, f.entry(), bx, top, bz, topColor);
        Shapes.vertex(buffer, f.entry(), bx, bottom, bz, bottomColor);
        Shapes.vertex(buffer, f.entry(), ax, bottom, az, bottomColor);
        Shapes.vertex(buffer, f.entry(), ax, bottom, az, bottomColor);
        Shapes.vertex(buffer, f.entry(), bx, bottom, bz, bottomColor);
        Shapes.vertex(buffer, f.entry(), bx, top, bz, topColor);
        Shapes.vertex(buffer, f.entry(), ax, top, az, topColor);
    }

    /** Три огонька с длинными хвостами кружат вокруг цели и перелетают на новую. */
    private static void ghosts(VertexConsumer buffer, Frame f, long now, float step) {
        if (anchor == null || anchor.squaredDistanceTo(f.pos()) > 200) {
            anchor = f.pos();
            for (int i = 0; i < TRAIL; i++) {
                PATH[i] = anchor;
                PATH_TIME[i] = now;
            }
        }
        anchor = anchor.lerp(f.pos(), 1 - Math.exp(-step / 1000f * 7));
        cursor = (cursor + 1) % TRAIL;
        PATH[cursor] = anchor;
        PATH_TIME[cursor] = now;

        float radius = (f.width() * 0.95f + 0.15f) * f.size();
        for (int lane = 0; lane < 3; lane++) {
            float offset = lane * MathHelper.TAU / 3;
            for (int k = 0; k < 28; k++) {
                float trail = k / 27f;
                long when = now - k * 14L;
                Vec3d base = anchor;
                // ближайшее запомненное положение в тот момент
                for (int back = 0; back < TRAIL; back++) {
                    int index = Math.floorMod(cursor - back, TRAIL);
                    base = PATH[index];
                    if (PATH_TIME[index] <= when) break;
                }
                float phase = f.time() * 3.1f + offset - k * 0.13f;
                double y = base.y + f.height() * (0.25f + lane * 0.25f) + MathHelper.sin(phase * 1.7f + lane) * 0.16f;
                float alpha = f.alpha() * (0.06f + 0.94f * (float) Math.pow(1f - trail, 1.5));
                float half = (0.19f - 0.12f * trail) * f.size();
                sprite(buffer, f, base.x + MathHelper.sin(phase) * radius, y, base.z + MathHelper.cos(phase) * radius,
                        half, 0, Shapes.alpha(DragonMesh.mix(f.color(), 0xFFFFFFFF, k == 0 ? 0.55f : 0f), alpha));
            }
        }
    }

    /** Значки летают по кругу и соединены тонкими нитями. */
    private static void stars(WorldRenderContext context, Frame f, String texture) {
        int count = 8;
        double[][] at = new double[count][];
        float radius = (f.width() * 1.1f + 0.2f) * f.size();
        for (int i = 0; i < count; i++) {
            float a = f.time() * 1.1f + MathHelper.TAU * i / count;
            at[i] = new double[] {f.pos().x + MathHelper.cos(a) * radius,
                    f.pos().y + f.height() * (0.5f + 0.34f * MathHelper.sin(f.time() * 1.7f + i * 2.3f)),
                    f.pos().z + MathHelper.sin(a) * radius};
        }
        VertexConsumer lines = context.consumers().getBuffer(Shapes.layer());
        int thread = Shapes.alpha(f.color(), 0.5f * f.alpha());
        for (int i = 0; i < count; i++) {
            double[] a = at[i], b = at[(i + 1) % count];
            float ax = (float) (a[0] - f.camera().x), ay = (float) (a[1] - f.camera().y),
                    az = (float) (a[2] - f.camera().z), bx = (float) (b[0] - f.camera().x),
                    by = (float) (b[1] - f.camera().y), bz = (float) (b[2] - f.camera().z);
            float t = 0.007f;
            Shapes.vertex(lines, f.entry(), ax, ay + t, az, thread);
            Shapes.vertex(lines, f.entry(), ax, ay - t, az, thread);
            Shapes.vertex(lines, f.entry(), bx, by - t, bz, thread);
            Shapes.vertex(lines, f.entry(), bx, by + t, bz, thread);
        }
        VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer(texture));
        for (int i = 0; i < count; i++) {
            float half = 0.17f * f.size() * (1f + 0.15f * MathHelper.sin(f.time() * 5f + i));
            sprite(buffer, f, at[i][0], at[i][1], at[i][2], half, MathHelper.sin(f.time() * 2f + i) * 0.5f,
                    Shapes.alpha(f.color(), f.alpha()));
        }
    }

    /** Мягкие огни поднимаются по спирали. */
    private static void bloom(VertexConsumer buffer, Frame f) {
        for (int i = 0; i < 40; i++) {
            float seed = (i * 0.61803f) % 1f, other = (i * 0.75487f) % 1f;
            float life = (f.time() * (0.22f + 0.2f * other) + seed) % 1f;
            float angle = other * MathHelper.TAU + f.time() * (i % 2 == 0 ? 1.4f : -1.1f);
            float radius = f.width() * (0.55f + 0.55f * seed) * f.size();
            float fade = Math.min(1f, Math.min(life, 1f - life) * 5f) * f.alpha();
            double x = f.pos().x + MathHelper.cos(angle) * radius, z = f.pos().z + MathHelper.sin(angle) * radius;
            double y = f.pos().y + life * f.height() * 1.15f;
            float half = (0.05f + 0.07f * seed) * f.size();
            sprite(buffer, f, x, y, z, half * 2.1f, 0, Shapes.alpha(f.color(), 0.4f * fade));
            sprite(buffer, f, x, y, z, half, 0, Shapes.alpha(DragonMesh.mix(f.color(), 0xFFFFFFFF, 0.5f), fade));
        }
    }
}
