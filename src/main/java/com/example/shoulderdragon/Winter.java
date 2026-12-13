package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** Атмосфера: снег, снежный покров, следы, искры, светлячки и лепестки. Всё только у тебя на экране. */
public final class Winter {
    private enum Kind { SNOW, SPARKLE, FIREFLY, PETAL }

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

    private record Cover(BlockPos pos, int light) {}

    private record Step(double x, double y, double z, float yaw, int born) {}

    private static final Random RANDOM = new Random();
    private static final List<Mote> MOTES = new ArrayList<>();
    private static final List<Cover> COVER = new ArrayList<>();
    private static final List<Step> STEPS = new ArrayList<>();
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
            for (int i = 0; i < 7; i++) spawn(client, Kind.SNOW, 16, 2, 11, 260);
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
                STEPS.add(new Step(pos.x + Math.cos(yaw) * side, pos.y + 0.022, pos.z + Math.sin(yaw) * side,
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

        Iterator<Mote> it = MOTES.iterator();
        while (it.hasNext()) {
            Mote m = it.next();
            m.px = m.x;
            m.py = m.y;
            m.pz = m.z;
            switch (m.kind) {
                case SNOW, PETAL -> {
                    m.x += Math.sin((ticks + m.life * 3 + m.age) * 0.05) * 0.012;
                    m.z += Math.cos((ticks + m.age) * 0.04) * 0.01;
                    m.y -= m.kind == Kind.SNOW ? 0.07 : 0.045;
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
            boolean landed = m.kind != Kind.SPARKLE && m.age % 2 == 0
                    && !client.world.getBlockState(BlockPos.ofFloored(m.x, m.y, m.z)).isAir();
            if (++m.age > m.life || landed) it.remove();
        }

        if (config.snowCover && ticks % 15 == 0) cover(client, player);
        if (!config.snowCover) COVER.clear();
    }

    private static void spawn(MinecraftClient client, Kind kind, double radius, double low, double high, int life) {
        if (MOTES.size() > 1400) return;
        double x = client.player.getX() + (RANDOM.nextDouble() - 0.5) * radius * 2;
        double y = client.player.getY() + low + RANDOM.nextDouble() * (high - low);
        double z = client.player.getZ() + (RANDOM.nextDouble() - 0.5) * radius * 2;
        // снег и лепестки не идут под крышей
        if (kind != Kind.FIREFLY && !client.world.isSkyVisible(BlockPos.ofFloored(x, y, z))) return;
        MOTES.add(new Mote(kind, x, y, z, life));
    }

    private static void cover(MinecraftClient client, ClientPlayerEntity player) {
        COVER.clear();
        int radius = 18;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                int x = player.getBlockX() + dx, z = player.getBlockZ() + dz;
                int y = client.world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z);
                if (Math.abs(y - player.getY()) > 14) continue;
                BlockPos above = new BlockPos(x, y, z);
                if (client.world.getBlockState(above).isAir()
                        && client.world.getBlockState(above.down()).isOpaqueFullCube()) {
                    COVER.add(new Cover(above, WorldRenderer.getLightmapCoordinates(client.world, above)));
                }
            }
        }
    }

    public static void render(WorldRenderContext context) {
        if (!DragonConfig.get().ambience) return;
        MinecraftClient client = MinecraftClient.getInstance();
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        Vec3d camera = context.worldState().cameraRenderState.pos;
        MatrixStack matrices = context.matrices();

        if (!COVER.isEmpty()) {
            VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer("snow"));
            matrices.push();
            MatrixStack.Entry entry = matrices.peek();
            for (Cover c : COVER) {
                float x = (float) (c.pos().getX() - camera.x), y = (float) (c.pos().getY() - camera.y) + 0.012f,
                        z = (float) (c.pos().getZ() - camera.z);
                Shapes.textured(buffer, entry, x, y, z, 0, 0, -1, c.light());
                Shapes.textured(buffer, entry, x, y, z + 1, 0, 1, -1, c.light());
                Shapes.textured(buffer, entry, x + 1, y, z + 1, 1, 1, -1, c.light());
                Shapes.textured(buffer, entry, x + 1, y, z, 1, 0, -1, c.light());
            }
            matrices.pop();
        }

        if (!STEPS.isEmpty()) {
            VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer("footprint"));
            for (Step s : STEPS) {
                float fade = 1f - (ticks + tickDelta - s.born()) / 200f;
                int color = Shapes.alpha(0xFF6FA8E8, MathHelper.clamp(fade, 0f, 1f) * 0.85f);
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

        if (!MOTES.isEmpty()) {
            VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer("flake"));
            for (Mote m : MOTES) {
                float fade = Math.min(1f, Math.min(m.age, m.life - m.age) / 10f);
                int color = switch (m.kind) {
                    case SNOW -> 0xFFFFFFFF;
                    case SPARKLE -> 0xFFBFE4FF;
                    case PETAL -> 0xFFFFAFCB;
                    case FIREFLY -> 0xFFE8FF70;
                };
                float size = switch (m.kind) {
                    case SNOW -> 0.04f;
                    case SPARKLE -> 0.05f;
                    case PETAL -> 0.06f;
                    case FIREFLY -> 0.045f + 0.02f * MathHelper.sin((m.age + tickDelta) * 0.2f);
                };
                matrices.push();
                matrices.translate(MathHelper.lerp(tickDelta, m.px, m.x) - camera.x,
                        MathHelper.lerp(tickDelta, m.py, m.y) - camera.y,
                        MathHelper.lerp(tickDelta, m.pz, m.z) - camera.z);
                matrices.multiply(client.gameRenderer.getCamera().getRotation());
                Shapes.sprite(buffer, matrices.peek(), size, Shapes.alpha(color, fade));
                matrices.pop();
            }
        }
    }
}
