package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.state.OutlineRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Круги при прыжке, пузыри при ударе, обводка блока и яркость. */
public final class WorldVisuals {
    private static final class Effect {
        final Vec3d pos;
        final boolean bubble;
        int age;

        Effect(Vec3d pos, boolean bubble) {
            this.pos = pos;
            this.bubble = bubble;
        }

        int life() {
            return bubble ? 12 : 22;
        }
    }

    private static final List<Effect> EFFECTS = new ArrayList<>();
    private static boolean wasOnGround = true;
    private static boolean gaveNightVision;

    public static void hit(Entity target) {
        if (!DragonConfig.get().hitBubble) return;
        EFFECTS.add(new Effect(target.getBoundingBox().getCenter(), true));
    }

    public static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            EFFECTS.clear();
            gaveNightVision = false;
            return;
        }
        if (client.isPaused()) return;
        DragonConfig config = DragonConfig.get();

        EFFECTS.removeIf(e -> ++e.age > e.life());
        boolean onGround = player.isOnGround();
        if (config.jumpCircles && wasOnGround && !onGround && player.getVelocity().y > 0.2) {
            EFFECTS.add(new Effect(new Vec3d(player.getX(), player.getY() + 0.03, player.getZ()), false));
        }
        wasOnGround = onGround;

        // яркость: невидимый эффект ночного зрения только у тебя на клиенте
        StatusEffectInstance current = player.getStatusEffect(StatusEffects.NIGHT_VISION);
        if (config.fullBright) {
            if (current == null || (gaveNightVision && current.getDuration() < 300)) {
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 600, 0, false, false, false));
                gaveNightVision = true;
            }
        } else if (gaveNightVision) {
            if (current != null && !current.shouldShowIcon()) player.removeStatusEffect(StatusEffects.NIGHT_VISION);
            gaveNightVision = false;
        }
    }

    public static void render(WorldRenderContext context) {
        if (EFFECTS.isEmpty()) return;
        MinecraftClient client = MinecraftClient.getInstance();
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        Vec3d camera = context.worldState().cameraRenderState.pos;
        MatrixStack matrices = context.matrices();
        VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer());
        int accent = DragonConfig.get().accentColor();

        for (Effect e : EFFECTS) {
            float t = Math.min(1f, (e.age + tickDelta) / e.life());
            float grow = 1 - (1 - t) * (1 - t);
            matrices.push();
            matrices.translate(e.pos.x - camera.x, e.pos.y - camera.y, e.pos.z - camera.z);
            if (e.bubble) {
                matrices.multiply(client.gameRenderer.getCamera().getRotation());
                float r = 0.2f + grow * 0.6f;
                Shapes.ring(buffer, matrices.peek(), r * 0.82f, r, true, Shapes.alpha(accent, (1 - t) * 0.9f));
                Shapes.ring(buffer, matrices.peek(), 0f, r * 0.82f, true, Shapes.alpha(accent, (1 - t) * 0.18f));
            } else {
                float r = 0.3f + grow * 1.1f;
                Shapes.ring(buffer, matrices.peek(), r - 0.09f, r, false, Shapes.alpha(accent, 1 - t));
                Shapes.ring(buffer, matrices.peek(), r - 0.35f, r - 0.09f, false, Shapes.alpha(accent, (1 - t) * 0.22f));
            }
            matrices.pop();
        }
    }

    /** Возвращает false, если обычную чёрную рамку блока рисовать не нужно. */
    public static boolean blockOutline(WorldRenderContext context, OutlineRenderState outline) {
        DragonConfig config = DragonConfig.get();
        if (!config.blockOverlay) return true;

        Vec3d camera = context.worldState().cameraRenderState.pos;
        MatrixStack matrices = context.matrices();
        VertexConsumer buffer = context.consumers().getBuffer(Shapes.layer());
        BlockPos pos = outline.pos();
        int edge = config.accentColor();
        int fill = Shapes.alpha(edge, 0.22f);
        float w = 0.008f;

        matrices.push();
        matrices.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
        MatrixStack.Entry entry = matrices.peek();
        for (Box b : outline.shape().getBoundingBoxes()) {
            float x0 = (float) b.minX - 0.003f, y0 = (float) b.minY - 0.003f, z0 = (float) b.minZ - 0.003f;
            float x1 = (float) b.maxX + 0.003f, y1 = (float) b.maxY + 0.003f, z1 = (float) b.maxZ + 0.003f;
            if (config.blockFill) Shapes.box(buffer, entry, x0, y0, z0, x1, y1, z1, fill);
            for (float y : new float[] {y0, y1}) {
                for (float z : new float[] {z0, z1}) Shapes.box(buffer, entry, x0, y - w, z - w, x1, y + w, z + w, edge);
                for (float x : new float[] {x0, x1}) Shapes.box(buffer, entry, x - w, y - w, z0, x + w, y + w, z1, edge);
            }
            for (float x : new float[] {x0, x1}) {
                for (float z : new float[] {z0, z1}) Shapes.box(buffer, entry, x - w, y0, z - w, x + w, y1, z + w, edge);
            }
        }
        matrices.pop();
        return false;
    }
}
