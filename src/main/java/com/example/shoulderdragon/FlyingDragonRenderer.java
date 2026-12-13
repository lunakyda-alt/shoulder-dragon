package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

public class FlyingDragonRenderer {
    public static void render(WorldRenderContext context) {
        DragonConfig config = DragonConfig.get();
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (!config.enabled || config.place != DragonConfig.Place.FLY) return;
        if (player == null || player.isInvisible() || context.consumers() == null) return;

        float tickDelta = context.tickCounter().getTickDelta(false);
        float time = player.age + tickDelta;
        float angle = time * 0.06f;
        double radius = 1.1 + 0.3 * config.size;

        Vec3d pos = player.getLerpedPos(tickDelta).add(
                MathHelper.cos(angle) * radius,
                player.getHeight() + 0.1 + MathHelper.sin(time * 0.12f) * 0.2,
                MathHelper.sin(angle) * radius);
        Vec3d camera = context.camera().getPos();

        MatrixStack matrices = context.matrixStack();
        matrices.push();
        matrices.translate(pos.x - camera.x, pos.y - camera.y, pos.z - camera.z);
        // носом по направлению полёта
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - angle * MathHelper.DEGREES_PER_RADIAN));
        matrices.scale(-config.size, -config.size, config.size);
        int light = WorldRenderer.getLightmapCoordinates(context.world(), BlockPos.ofFloored(pos));
        DragonModel.get().render(matrices, context.consumers(), light, time, true);
        matrices.pop();
    }
}
