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
import net.minecraft.sound.SoundEvents;
import net.minecraft.client.sound.PositionedSoundInstance;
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
    private static final int PARTICLES_END = 80;

    private static final class Kill {
        Vec3d pos;
        Vec3d from;
        float width;
        float height;
        List<Vec3d> body;
        boolean dragon;
        int age;
    }

    /** Кого ты недавно бил и сколько тиков об этом помнить. */
    private static final Map<LivingEntity, Integer> HIT = new HashMap<>();
    private static final List<Kill> KILLS = new ArrayList<>();
    private static final Random RANDOM = new Random();

    public static void hit(LivingEntity target) {
        HIT.put(target, 100);
    }

    public static boolean dragonBusy() {
        return KILLS.stream().anyMatch(k -> k.dragon);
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
                if (DragonConfig.get().sounds) {
                    client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.ENTITY_ITEM_PICKUP, 0.5f, 1f));
                }
            }
            if (kill.age > (kill.dragon ? DRAGON_END : PARTICLES_END)) kills.remove();
        }
    }

    private static void start(MinecraftClient client, LivingEntity target) {
        DragonConfig config = DragonConfig.get();
        if (config.enabled) DragonState.express(client.player, 5);
        if (config.killEffect == DragonConfig.KillEffect.OFF) return;
        Kill kill = new Kill();
        kill.pos = target.getLerpedPos(1f);
        kill.width = target.getWidth();
        kill.height = target.getHeight();
        kill.dragon = config.killEffect == DragonConfig.KillEffect.DRAGON && config.enabled && !dragonBusy();
        kill.from = DragonPositions.current(client.player, 0, 1f);
        kill.body = silhouette(target);
        KILLS.add(kill);
    }

    /** Точки по поверхности тела: для людей голова, туловище, руки и ноги, для остальных коробка. */
    private static List<Vec3d> silhouette(LivingEntity target) {
        List<Vec3d> points = new ArrayList<>();
        if (target instanceof PlayerEntity || (target.getHeight() > 1.6f && target.getWidth() < 0.8f)) {
            float[][] parts = {{-4, 24, -4, 4, 32, 4}, {-4, 12, -2, 4, 24, 2}, {-8, 12, -2, -4, 24, 2},
                    {4, 12, -2, 8, 24, 2}, {-4, 0, -2, 0, 12, 2}, {0, 0, -2, 4, 12, 2}};
            for (float[] p : parts) surface(points, p, 2f, 0.9375f / 16f);
        } else {
            float w = target.getWidth() * 8, h = target.getHeight() * 16;
            surface(points, new float[] {-w, 0, -w, w, h, w}, Math.max(2f, h / 14), 1f / 16f);
        }
        float yaw = -target.bodyYaw * MathHelper.RADIANS_PER_DEGREE;
        return points.stream().map(p -> p.rotateY(yaw)).toList();
    }

    private static void surface(List<Vec3d> out, float[] box, float step, float scale) {
        for (float x = box[0]; x <= box[3]; x += step) {
            for (float y = box[1]; y <= box[4]; y += step) {
                for (float z = box[2]; z <= box[5]; z += step) {
                    boolean skin = x == box[0] || y == box[1] || z == box[2]
                            || x + step > box[3] || y + step > box[4] || z + step > box[5];
                    if (skin) out.add(new Vec3d(x * scale, y * scale, z * scale));
                }
            }
        }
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
            particles(context, matrices, camera, kill, age, accent);
            if (kill.dragon) dragon(context, matrices, camera, kill, age, tickDelta);
        }
    }

    private static void particles(WorldRenderContext context, MatrixStack matrices, Vec3d camera, Kill kill,
                                  float age, int accent) {
        MinecraftClient client = MinecraftClient.getInstance();
        float burst = kill.dragon ? POP : 30;
        float life = kill.dragon ? DRAGON_END : PARTICLES_END;
        float apart = Math.max(0, age - burst) / (life - burst);
        if (kill.dragon && age < FLY_IN) return;
        VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer("flake"));
        int i = 0;
        for (Vec3d p : kill.body) {
            Random random = new Random(i++ * 7919L);
            double spread = kill.dragon ? 3.0 : 0.8;
            Vec3d drift = new Vec3d(random.nextDouble() - 0.5, random.nextDouble() * 0.9, random.nextDouble() - 0.5)
                    .multiply(spread * apart * apart + (kill.dragon ? 1.5 * apart : 0.3 * apart));
            // в хватке хвоста силуэт сжимается
            double squeeze = kill.dragon ? 1 - 0.35 * MathHelper.clamp((age - FLY_IN) / (POP - FLY_IN), 0f, 1f) : 1;
            if (apart > 0) squeeze = 1;
            Vec3d at = kill.pos.add(p.x * squeeze, p.y, p.z * squeeze).add(drift);
            float twinkle = 0.75f + 0.25f * MathHelper.sin(age * 0.5f + i);
            int color = DragonMesh.mix(accent, 0xFFFFFFFF, random.nextFloat() * 0.7f);
            matrices.push();
            matrices.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            matrices.multiply(client.gameRenderer.getCamera().getRotation());
            Shapes.sprite(buffer, matrices.peek(), 0.045f * twinkle, Shapes.alpha(color, 1f - apart));
            matrices.pop();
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
