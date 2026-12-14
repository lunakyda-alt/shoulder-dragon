package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Атмосфера: снег, снежный покров, следы, искры, светлячки и лепестки. Всё только у тебя на экране. */
public final class Winter {
    private enum Kind { SNOW, FLURRY, CRYSTAL, SPARKLE, FIREFLY, PETAL, STEAM }

    private static final class Mote {
        final Kind kind;
        double x, y, z, px, py, pz, vx, vy, vz;
        int age;
        final int life;

        Mote(Kind kind, double x, double y, double z, int life) {
            this.kind = kind;
            this.x = px = x;
            this.y = py = y;
            this.z = pz = z;
            this.life = life;
        }
    }

    /** Один блок под снегом: высоты в сетке 3x3 (углы, середины краёв, центр), по строкам z. */
    private record Cover(BlockPos pos, int light, float[] h) {}

    private record Step(double x, double y, double z, float yaw, int born) {}

    private static final Random RANDOM = new Random();
    private static final List<Mote> MOTES = new ArrayList<>();
    private static final List<Cover> COVER = new ArrayList<>();
    private static final List<Step> STEPS = new ArrayList<>();
    private static final float DEPTH = 0.12f;
    private static final Set<BlockPos> SNOWED = new HashSet<>();
    private static final ArrayDeque<Vec3d> TRAIL = new ArrayDeque<>();
    private static final Identifier SNOW_TEXTURE =
            Identifier.of(ShoulderDragonClient.MOD_ID, "textures/entity/snow.png");
    private static final int RADIUS = 22;
    private static final float EDGE = 0.012f;
    private static BlockPos coveredAt;
    private static int coveredTick;
    private static int ticks;
    private static double walked;
    private static Vec3d last = Vec3d.ZERO;
    private static boolean leftFoot;

    public static void tick(MinecraftClient client) {
        DragonConfig config = DragonConfig.get();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || !config.ambience) {
            MOTES.clear();
            COVER.clear();
            STEPS.clear();
            TRAIL.clear();
            SNOWED.clear();
            Festive.clear();
            coveredAt = null;
            return;
        }
        if (client.isPaused()) return;
        ticks++;

        if (config.time != DragonConfig.TimeMode.OFF) {
            long time = switch (config.time) {
                case DAY -> 6000L;
                case SUNSET -> 12800L;
                default -> 18000L;
            };
            client.world.setTime(client.world.getTime(), time, false);
        }

        if (config.snow) {
            // два слоя: мелкий снег рядом и крупные хлопья вдали дают глубину
            int thick = config.blizzard ? 2 : 1;
            for (int i = 0; i < 5 * thick; i++) spawn(client, Kind.SNOW, 9, 0, 8, 200);
            for (int i = 0; i < 4 * thick; i++) spawn(client, Kind.FLURRY, 24, 0, 13, 220);
            spawn(client, Kind.CRYSTAL, 8, 0, 6, 200);
        }
        // пар изо рта на морозе, виден от третьего лица
        if (config.breathSteam && ticks % 70 < 8 && !client.options.getPerspective().isFirstPerson()) {
            Vec3d look = player.getRotationVector();
            Vec3d mouth = player.getEyePos().add(look.multiply(0.4)).add(0, -0.15, 0);
            Mote m = new Mote(Kind.STEAM, mouth.x, mouth.y, mouth.z, 24);
            m.vx = look.x * 0.025 + (RANDOM.nextDouble() - 0.5) * 0.008;
            m.vy = 0.006;
            m.vz = look.z * 0.025 + (RANDOM.nextDouble() - 0.5) * 0.008;
            MOTES.add(m);
        }
        if (config.petals) spawn(client, Kind.PETAL, 12, 2, 8, 220);
        if (config.fireflies && ticks % 4 == 0) spawn(client, Kind.FIREFLY, 10, 0, 3, 160);

        Vec3d pos = new Vec3d(player.getX(), player.getY(), player.getZ());
        double moved = Math.hypot(pos.x - last.x, pos.z - last.z);
        if (moved > 3) moved = 0; // телепорт
        float yaw = (float) Math.atan2(-(pos.x - last.x), pos.z - last.z);
        last = pos;
        if (moved > 0.02 && player.isOnGround()) {
            walked += moved;
            if (config.footprints && walked > 0.65) {
                walked = 0;
                leftFoot = !leftFoot;
                double side = leftFoot ? 0.14 : -0.14;
                // на снегу след должен лежать поверх снежного слоя
                double lift = SNOWED.contains(BlockPos.ofFloored(pos.x, pos.y + 0.01, pos.z)) ? DEPTH + 0.008 : 0.022;
                STEPS.add(new Step(pos.x + Math.cos(yaw) * side, pos.y + lift, pos.z + Math.sin(yaw) * side,
                        yaw, ticks));
            }
            if (config.sparkles) {
                for (int i = 0; i < 2; i++) {
                    Mote m = new Mote(Kind.SPARKLE, pos.x + (RANDOM.nextDouble() - 0.5) * 0.5, pos.y + 0.1,
                            pos.z + (RANDOM.nextDouble() - 0.5) * 0.5, 30);
                    m.vy = 0.02 + RANDOM.nextDouble() * 0.04;
                    MOTES.add(m);
                }
            }
        }
        STEPS.removeIf(s -> ticks - s.born() > 200);
        // лента за спиной: последние полторы секунды пути
        if (config.ribbon && moved > 0.02) TRAIL.addFirst(pos);
        else TRAIL.pollLast();
        while (TRAIL.size() > 30) TRAIL.pollLast();

        Iterator<Mote> it = MOTES.iterator();
        while (it.hasNext()) {
            Mote m = it.next();
            m.px = m.x;
            m.py = m.y;
            m.pz = m.z;
            switch (m.kind) {
                case SNOW, FLURRY, CRYSTAL, PETAL -> {
                    m.x += Math.sin((ticks + m.life * 3 + m.age) * 0.05) * 0.012;
                    m.z += Math.cos((ticks + m.age) * 0.04) * 0.01;
                    // ветер порывами, в метель сильный
                    double gust = 0.5 + 0.5 * Math.sin(ticks * 0.017);
                    m.x += config.blizzard ? 0.09 + 0.08 * gust : 0.006 + 0.022 * gust;
                    m.y -= m.kind == Kind.SNOW ? 0.065 : m.kind == Kind.FLURRY ? 0.085
                            : m.kind == Kind.CRYSTAL ? 0.038 : 0.045;
                }
                case STEAM -> {
                    m.x += m.vx;
                    m.y += m.vy;
                    m.z += m.vz;
                    m.vx *= 0.93;
                    m.vz *= 0.93;
                }
                case SPARKLE -> {
                    m.y += m.vy;
                    m.vy -= 0.003;
                }
                case FIREFLY -> {
                    m.vx = MathHelper.clamp(m.vx + (RANDOM.nextDouble() - 0.5) * 0.012, -0.04, 0.04);
                    m.vy = MathHelper.clamp(m.vy + (RANDOM.nextDouble() - 0.5) * 0.008, -0.02, 0.02);
                    m.vz = MathHelper.clamp(m.vz + (RANDOM.nextDouble() - 0.5) * 0.012, -0.04, 0.04);
                    m.x += m.vx;
                    m.y += m.vy;
                    m.z += m.vz;
                }
            }
            boolean landed = m.kind != Kind.SPARKLE && m.kind != Kind.STEAM && m.age % 2 == 0
                    && !client.world.getBlockState(BlockPos.ofFloored(m.x, m.y, m.z)).isAir();
            if (++m.age > m.life || landed) it.remove();
        }

        if (!config.snowCover) {
            COVER.clear();
            SNOWED.clear();
        }
        if (config.snowCover || config.lights || config.icicles) {
            // пересчитываем, только когда отошёл или прошло несколько секунд
            if (coveredAt == null || ticks - coveredTick > 100
                    || !coveredAt.isWithinDistance(player.getBlockPos(), 4)) {
                coveredAt = player.getBlockPos();
                coveredTick = ticks;
                cover(client, player);
            }
        } else {
            Festive.clear();
            coveredAt = null;
        }
    }

    private static void spawn(MinecraftClient client, Kind kind, double radius, double low, double high, int life) {
        if (MOTES.size() > 1600) return;
        double x = client.player.getX() + (RANDOM.nextDouble() - 0.5) * radius * 2;
        double y = client.player.getY() + low + RANDOM.nextDouble() * (high - low);
        double z = client.player.getZ() + (RANDOM.nextDouble() - 0.5) * radius * 2;
        // снег и лепестки не идут под крышей
        if (kind != Kind.FIREFLY && !client.world.isSkyVisible(BlockPos.ofFloored(x, y, z))) return;
        MOTES.add(new Mote(kind, x, y, z, life));
    }

    private static void cover(MinecraftClient client, ClientPlayerEntity player) {
        COVER.clear();
        SNOWED.clear();
        int radius = RADIUS;
        List<BlockPos> found = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                int x = player.getBlockX() + dx, z = player.getBlockZ() + dz;
                int y = client.world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
                if (Math.abs(y - player.getY()) > 20) continue;
                BlockPos above = new BlockPos(x, y, z);
                var here = client.world.getBlockState(above);
                var below = client.world.getBlockState(above.down());
                // снег ложится на целые блоки и листву, под траву и цветы тоже
                boolean empty = here.getFluidState().isEmpty()
                        && here.getCollisionShape(client.world, above).isEmpty();
                if (empty && (below.isOpaqueFullCube() || below.isIn(BlockTags.LEAVES))) found.add(above);
            }
        }
        // ближние первыми: им достаются украшения
        found.sort(java.util.Comparator.comparingDouble(p -> p.getSquaredDistance(player.getBlockPos())));
        Festive.decorate(client.world, found);
        if (!DragonConfig.get().snowCover) return;
        SNOWED.addAll(found);
        for (BlockPos pos : found) {
            float[] h = new float[9];
            for (int j = 0; j < 3; j++) {
                for (int i = 0; i < 3; i++) h[j * 3 + i] = height(pos, i, j);
            }
            COVER.add(new Cover(pos, WorldRenderer.getLightmapCoordinates(client.world, pos), h));
        }
    }

    /** Высота снега в точке сетки блока: у открытого края спадает к земле, внутри лежит волнами. */
    private static float height(BlockPos pos, int i, int j) {
        for (int dx = i == 0 ? -1 : 0; dx <= (i == 2 ? 1 : 0); dx++) {
            for (int dz = j == 0 ? -1 : 0; dz <= (j == 2 ? 1 : 0); dz++) {
                if ((dx != 0 || dz != 0) && !SNOWED.contains(pos.add(dx, 0, dz))) return EDGE;
            }
        }
        double x = pos.getX() + i / 2.0, z = pos.getZ() + j / 2.0;
        double wave = Math.sin(x * 1.3 + z * 0.4) * Math.cos(z * 1.1 - x * 0.3) + 0.5 * Math.sin(x * 2.9 + z * 2.3);
        return (float) (0.11 + 0.035 * wave);
    }

    private static void snow(VertexConsumer buffer, MatrixStack.Entry entry, Cover c, float x, float y, float z,
                             int i, int j) {
        float height = c.h()[j * 3 + i];
        // текстура тянется на 8 блоков, поэтому узор не повторяется на каждом
        float u = (Math.floorMod(c.pos().getX(), 8) + i / 2f) / 8f;
        float v = (Math.floorMod(c.pos().getZ(), 8) + j / 2f) / 8f;
        int color = DragonMesh.mix(0xFFD3DEF2, 0xFFFFFFFF, MathHelper.clamp(height / 0.12f, 0f, 1f));
        Shapes.textured(buffer, entry, x + i / 2f, y + height, z + j / 2f, u, v, color, c.light());
    }

    private static void motes(WorldRenderContext context, MatrixStack matrices, Vec3d camera, float tickDelta,
                              RenderLayer layer, boolean crystals) {
        VertexConsumer buffer = context.consumers().getBuffer(layer);
        MatrixStack.Entry entry = matrices.peek();
        Shapes.Facing facing = new Shapes.Facing();
        for (Mote m : MOTES) {
            if ((m.kind == Kind.CRYSTAL) != crystals) continue;
            float fade = Math.min(1f, Math.min(m.age, m.life - m.age) / 20f);
            int color = switch (m.kind) {
                case SNOW, FLURRY -> 0xFFFFFFFF;
                case STEAM -> 0xFFEAF2FF;
                case CRYSTAL -> 0xFFEAF6FF;
                case SPARKLE -> 0xFFBFE4FF;
                case PETAL -> 0xFFFFAFCB;
                case FIREFLY -> 0xFFE8FF70;
            };
            // у каждой снежинки свой размер: мелкие и крупные дают глубину
            float own = (m.life + System.identityHashCode(m) % 97) % 11 / 10f;
            float size = switch (m.kind) {
                case SNOW -> 0.016f + own * own * 0.034f;
                case FLURRY -> 0.045f + own * 0.04f;
                case STEAM -> 0.05f + m.age * 0.007f;
                case CRYSTAL -> 0.07f + own * 0.04f;
                case SPARKLE -> 0.05f;
                case PETAL -> 0.06f;
                case FIREFLY -> 0.06f + 0.02f * MathHelper.sin((m.age + tickDelta) * 0.2f);
            };
            float turn = crystals || m.kind == Kind.PETAL ? (m.age + tickDelta) * 0.025f + own * 6f : 0;
            facing.sprite(buffer, entry, (float) (MathHelper.lerp(tickDelta, m.px, m.x) - camera.x),
                    (float) (MathHelper.lerp(tickDelta, m.py, m.y) - camera.y),
                    (float) (MathHelper.lerp(tickDelta, m.pz, m.z) - camera.z),
                    size, turn, Shapes.alpha(color, m.kind == Kind.STEAM ? 0.4f * (1f - m.age / (float) m.life)
                            : fade * (m.kind == Kind.FLURRY ? 0.75f : 0.95f)));
        }
    }

    public static void render(WorldRenderContext context) {
        if (!DragonConfig.get().ambience) return;
        MinecraftClient client = MinecraftClient.getInstance();
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        Vec3d camera = context.worldState().cameraRenderState.pos;
        MatrixStack matrices = context.matrices();

        if (!COVER.isEmpty()) {
            // непрозрачный слой: его не надо сортировать каждый кадр
            VertexConsumer buffer = context.consumers().getBuffer(RenderLayers.entitySolid(SNOW_TEXTURE));
            MatrixStack.Entry entry = matrices.peek();
            var forward = client.gameRenderer.getCamera().getRotation().transform(new org.joml.Vector3f(0, 0, -1));
            for (Cover c : COVER) {
                float x = (float) (c.pos().getX() - camera.x), y = (float) (c.pos().getY() - camera.y),
                        z = (float) (c.pos().getZ() - camera.z);
                // то, что за спиной, не рисуем
                if ((x + 0.5f) * forward.x + y * forward.y + (z + 0.5f) * forward.z < -2.5f) continue;
                for (int j = 0; j < 2; j++) {
                    for (int i = 0; i < 2; i++) {
                        snow(buffer, entry, c, x, y, z, i, j);
                        snow(buffer, entry, c, x, y, z, i, j + 1);
                        snow(buffer, entry, c, x, y, z, i + 1, j + 1);
                        snow(buffer, entry, c, x, y, z, i + 1, j);
                    }
                }
            }
        }

        if (TRAIL.size() > 1) {
            VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer());
            MatrixStack.Entry entry = matrices.peek();
            Vec3d previous = null;
            int i = 0;
            int ice = DragonMesh.mix(0xFF9FDCFF, DragonConfig.get().accentColor(), 0.25f);
            for (Vec3d point : TRAIL) {
                if (previous != null) {
                    float near = 0.55f * (1f - (i - 1) / (float) TRAIL.size());
                    float far = 0.55f * (1f - i / (float) TRAIL.size());
                    float ax = (float) (previous.x - camera.x), ay = (float) (previous.y - camera.y),
                            az = (float) (previous.z - camera.z), bx = (float) (point.x - camera.x),
                            by = (float) (point.y - camera.y), bz = (float) (point.z - camera.z);
                    Shapes.vertex(buffer, entry, ax, ay + 0.15f, az, Shapes.alpha(ice, near));
                    Shapes.vertex(buffer, entry, ax, ay + 0.75f, az, Shapes.alpha(ice, 0f));
                    Shapes.vertex(buffer, entry, bx, by + 0.75f, bz, Shapes.alpha(ice, 0f));
                    Shapes.vertex(buffer, entry, bx, by + 0.15f, bz, Shapes.alpha(ice, far));
                }
                previous = point;
                i++;
            }
        }

        if (!STEPS.isEmpty()) {
            VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer("footprint"));
            for (Step s : STEPS) {
                float fade = 1f - (ticks + tickDelta - s.born()) / 200f;
                int color = Shapes.alpha(0xFF8195BC, MathHelper.clamp(fade * 2f, 0f, 1f) * 0.8f);
                matrices.push();
                matrices.translate(s.x() - camera.x, s.y() - camera.y, s.z() - camera.z);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotation(-s.yaw()));
                MatrixStack.Entry entry = matrices.peek();
                Shapes.textured(buffer, entry, -0.11f, 0, -0.17f, 0, 1, color, 0xF000F0);
                Shapes.textured(buffer, entry, -0.11f, 0, 0.17f, 0, 0, color, 0xF000F0);
                Shapes.textured(buffer, entry, 0.11f, 0, 0.17f, 1, 0, color, 0xF000F0);
                Shapes.textured(buffer, entry, 0.11f, 0, -0.17f, 1, 1, color, 0xF000F0);
                matrices.pop();
            }
        }

        Festive.render(context, ticks + tickDelta);

        if (!MOTES.isEmpty()) {
            motes(context, matrices, camera, tickDelta, Shapes.layer("flake"), false);
            motes(context, matrices, camera, tickDelta, Shapes.layer("crystal"), true);
        }
    }
}
