package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Анимации после убийства: дракончик душит хвостом или тело остаётся из частиц. */
public final class KillEffects {
    private static final int FLY_IN = 20;
    private static final int POP = 70;
    private static final int DRAGON_END = 95;
    private static final int PARTICLES_END = 120;
    private static final int CLOUD_END = 170;

    private static final class Kill {
        Vec3d pos;
        Vec3d from;
        float width;
        float height;
        List<Cloud.Dot> body;
        float yaw;
        boolean dragon;
        DragonConfig.KillEffect mode;
        int seed;
        int age;
    }

    /** Кого ты недавно бил и сколько тиков об этом помнить. */
    private static final Map<LivingEntity, Integer> HIT = new HashMap<>();
    private static final List<Kill> KILLS = new ArrayList<>();
    private static final Random RANDOM = new Random();
    private static int kills;

    public static int kills() {
        return kills;
    }

    public static void hit(LivingEntity target) {
        HIT.put(target, 100);
    }

    public static boolean dragonBusy() {
        return KILLS.stream().anyMatch(k -> k.dragon && k.age <= DRAGON_END);
    }

    public static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            HIT.clear();
            KILLS.clear();
            return;
        }
        if (client.isPaused()) return;

        Iterator<Map.Entry<LivingEntity, Integer>> it = HIT.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<LivingEntity, Integer> entry = it.next();
            LivingEntity target = entry.getKey();
            if (target.getEntityWorld() == client.world && (target.isDead() || target.getHealth() <= 0)) {
                start(client, target);
                it.remove();
            } else if (entry.getValue() <= 0 || target.isRemoved()) {
                it.remove();
            } else {
                entry.setValue(entry.getValue() - 1);
            }
        }

        Iterator<Kill> kills = KILLS.iterator();
        while (kills.hasNext()) {
            Kill kill = kills.next();
            kill.age++;
            if (kill.dragon && kill.age == POP) {
                Vec3d c = kill.pos.add(0, kill.height / 2, 0);
                for (int i = 0; i < 30; i++) {
                    client.world.addParticleClient(ParticleTypes.POOF, c.x, c.y, c.z,
                            (RANDOM.nextDouble() - 0.5) * 0.4, (RANDOM.nextDouble() - 0.3) * 0.3,
                            (RANDOM.nextDouble() - 0.5) * 0.4);
                }
            }
            if (kill.age > end(kill)) kills.remove();
        }
    }

    private static int end(Kill kill) {
        return switch (kill.mode) {
            case DRONE -> KillShows.DRONE_END;
            case BLACKHOLE -> KillShows.HOLE_END;
            default -> kill.dragon ? CLOUD_END : PARTICLES_END;
        };
    }

    private static void start(MinecraftClient client, LivingEntity target) {
        DragonConfig config = DragonConfig.get();
        // тестовый игрок в счёт не идёт
        if (!TestDummy.is(target)) kills++;
        if (config.enabled) DragonState.express(client.player, 5);
        if (config.killEffect == DragonConfig.KillEffect.OFF) return;
        Kill kill = new Kill();
        kill.pos = target.getLerpedPos(1f);
        kill.width = target.getWidth();
        kill.height = target.getHeight();
        kill.dragon = config.killEffect == DragonConfig.KillEffect.DRAGON && config.enabled && !dragonBusy();
        kill.mode = config.killEffect;
        kill.seed = RANDOM.nextInt();
        // дрон вылетает прямо от тебя, чуть впереди камеры
        kill.from = config.killEffect == DragonConfig.KillEffect.DRONE
                ? client.player.getEyePos().add(client.player.getRotationVector().multiply(0.8)).add(0, -0.25, 0)
                : DragonPositions.current(client.player, 0, 1f);
        kill.body = Cloud.make(shape(target), RANDOM.nextLong());
        kill.yaw = -target.bodyYaw * MathHelper.RADIANS_PER_DEGREE;
        // само тело убираем сразу: его заменяют частицы, дрон или чёрная дыра
        if (kill.mode != DragonConfig.KillEffect.DRAGON && !(target instanceof ClientPlayerEntity)) {
            for (net.minecraft.entity.Entity.RemovalReason reason : net.minecraft.entity.Entity.RemovalReason.values()) {
                if (reason.name().equals("KILLED")) client.world.removeEntity(target.getId(), reason);
            }
        }
        if (KILLS.size() >= 3) KILLS.remove(0);
        KILLS.add(kill);
    }

    /** Коробки, из которых складывается тело: для людей по частям, для остальных одна. */
    private static double[][] shape(LivingEntity target) {
        if (target instanceof PlayerEntity || (target.getHeight() > 1.6f && target.getWidth() < 0.8f)) {
            return Cloud.human();
        }
        double w = target.getWidth() / 2, h = target.getHeight();
        return new double[][] {{-w, 0, -w, w, h, w}};
    }

    public static void render(WorldRenderContext context) {
        if (KILLS.isEmpty()) return;
        MinecraftClient client = MinecraftClient.getInstance();
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        Vec3d camera = context.worldState().cameraRenderState.pos;
        MatrixStack matrices = context.matrices();
        int accent = DragonConfig.get().accentColor();

        for (Kill kill : KILLS) {
            float age = kill.age + tickDelta;
            if (kill.mode == DragonConfig.KillEffect.DRONE || kill.mode == DragonConfig.KillEffect.BLACKHOLE) {
                KillShows.Target target = new KillShows.Target(kill.pos, kill.width, kill.height, kill.body, kill.yaw,
                        kill.from, kill.seed);
                if (kill.mode == DragonConfig.KillEffect.DRONE) {
                    KillShows.drone(context, matrices, camera, target, age, accent);
                } else {
                    KillShows.hole(context, matrices, camera, target, age, accent);
                }
                continue;
            }
            particles(context, matrices, camera, kill, age, accent);
            if (kill.dragon && age <= DRAGON_END) dragon(context, matrices, camera, kill, age, tickDelta);
        }
    }

    /** Тысячи частиц в форме тела, каждая гаснет в своё время. */
    private static void particles(WorldRenderContext context, MatrixStack matrices, Vec3d camera, Kill kill,
                                  float age, int accent) {
        // в режиме дракона тело рассыпается, когда хвост сжался
        if (kill.dragon && age < FLY_IN) return;
        float start = kill.dragon ? POP : 25;
        float life = kill.dragon ? CLOUD_END : PARTICLES_END;
        float time = MathHelper.clamp((age - start) / (life - start), 0f, 1f);
        double squeeze = kill.dragon && age < POP
                ? 1 - 0.3 * MathHelper.clamp((age - FLY_IN) / (POP - FLY_IN), 0f, 1f) : 1;
        double burst = kill.dragon ? 3.5 : 1;

        var view = MinecraftClient.getInstance().gameRenderer.getCamera().getRotation();
        org.joml.Vector3f right = new org.joml.Vector3f(1, 0, 0).rotate(view);
        org.joml.Vector3f up = new org.joml.Vector3f(0, 1, 0).rotate(view);
        VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer("glow"));
        MatrixStack.Entry entry = matrices.peek();
        float cos = MathHelper.cos(kill.yaw), sin = MathHelper.sin(kill.yaw);
        float ox = (float) (kill.pos.x - camera.x), oy = (float) (kill.pos.y - camera.y),
                oz = (float) (kill.pos.z - camera.z);
        int hot = DragonMesh.mix(accent, 0xFFFF3A6E, 0.4f);

        for (Cloud.Dot dot : kill.body) {
            float alpha = time < dot.fade() * 0.6f ? 1f : 1f - (time - dot.fade() * 0.6f) / 0.4f;
            if (alpha <= 0f) continue;
            double push = time * time * burst;
            double x = (dot.x() * cos + dot.z() * sin) * squeeze + dot.vx() * push;
            double z = (dot.z() * cos - dot.x() * sin) * squeeze + dot.vz() * push;
            double y = dot.y() + dot.vy() * push + Math.sin(age * 0.15 + dot.tone() * 30) * 0.012;
            float half = dot.size() * (0.85f + 0.15f * MathHelper.sin(age * 0.4f + dot.tone() * 50));
            int color = Shapes.alpha(DragonMesh.mix(hot, 0xFFFFE3EE, dot.tone()), 0.85f * alpha);
            float px = ox + (float) x, py = oy + (float) y, pz = oz + (float) z;
            float ax = (right.x + up.x) * half, ay = (right.y + up.y) * half, az = (right.z + up.z) * half;
            float bx = (right.x - up.x) * half, by = (right.y - up.y) * half, bz = (right.z - up.z) * half;
            Shapes.textured(buffer, entry, px - ax, py - ay, pz - az, 0, 1, color, 0xF000F0);
            Shapes.textured(buffer, entry, px + bx, py + by, pz + bz, 1, 1, color, 0xF000F0);
            Shapes.textured(buffer, entry, px + ax, py + ay, pz + az, 1, 0, color, 0xF000F0);
            Shapes.textured(buffer, entry, px - bx, py - by, pz - bz, 0, 0, color, 0xF000F0);
        }
    }

    private static void dragon(WorldRenderContext context, MatrixStack matrices, Vec3d camera, Kill kill,
                               float age, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        float time = client.player.age + tickDelta;
        float grip = MathHelper.clamp((age - FLY_IN) / (POP - FLY_IN), 0f, 1f);
        // место дракончика: над плечом жертвы, кружит, пока душит
        float around = age * 0.09f;
        Vec3d perch = kill.pos.add(MathHelper.cos(around) * kill.width, kill.height + 0.15,
                MathHelper.sin(around) * kill.width);
        Vec3d at;
        if (age < FLY_IN) {
            float t = age / FLY_IN;
            float smooth = t * t * (3 - 2 * t);
            at = kill.from.lerp(perch, smooth).add(0, MathHelper.sin(t * MathHelper.PI) * 0.7, 0);
        } else if (age < POP) {
            at = perch;
        } else {
            float t = MathHelper.clamp((age - POP) / (DRAGON_END - POP), 0f, 1f);
            at = perch.lerp(DragonPositions.current(client.player, 0, tickDelta), t * t * (3 - 2 * t));
        }
        int light = WorldRenderer.getLightmapCoordinates(client.world, BlockPos.ofFloored(at));
        VertexConsumer buffer = context.consumers().getBuffer(DragonDraw.layer());

        // носом к жертве, при перелёте по направлению полёта
        Vec3d look = age < FLY_IN ? perch.subtract(kill.from)
                : age < POP ? kill.pos.subtract(at) : client.player.getLerpedPos(tickDelta).subtract(at);
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        matrices.push();
        matrices.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - yaw));
        DragonDraw.world(matrices, buffer, new DragonMesh.Pose(time, 1f, false, age < POP ? 2 : 5, 0f,
                age < POP && age >= FLY_IN ? 0.6f : 0f), light);
        matrices.pop();

        if (age >= FLY_IN && age < POP) {
            float radius = kill.width * (1.25f - 0.55f * grip);
            matrices.push();
            matrices.translate(kill.pos.x - camera.x, kill.pos.y - camera.y, kill.pos.z - camera.z);
            DragonMesh.coil(DragonDraw.worldOut(matrices.peek(), buffer, light), radius * 16f, kill.height * 16f,
                    MathHelper.clamp(grip * 2.2f, 0.05f, 1f), time, DragonDraw.color(0, time));
            matrices.pop();
        }
    }
}
