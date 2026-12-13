package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

/** Летающие и взлетающие дракончики, а также имя над дракончиком. */
public class FlyingDragonRenderer {
    public static void render(WorldRenderContext context) {
        DragonConfig config = DragonConfig.get();
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (!config.enabled || player == null || client.world == null || player.isInvisible()) return;

        float tickDelta = client.getRenderTickCounter().getTickProgress(false);
        float time = player.age + tickDelta;
        float flight = DragonState.flight(tickDelta);
        boolean firstPerson = client.options.getPerspective().isFirstPerson();
        // при открытом меню от третьего лица летающих уже рисует DragonFeatureRenderer
        boolean drawFlying = flight > 0f && !(client.currentScreen instanceof DragonScreen && !firstPerson);
        boolean drawName = !config.name.isBlank() && (flight > 0f || !firstPerson);
        if (!drawFlying && !drawName) return;

        Vec3d camera = context.worldState().cameraRenderState.pos;
        MatrixStack matrices = context.matrices();
        VertexConsumerProvider consumers = context.consumers();
        DragonDraw.Sink sink = (model, pose, stack, light, color) -> {
            model.setAngles(pose);
            model.getRootPart().render(stack, consumers.getBuffer(model.layer()), light,
                    OverlayTexture.DEFAULT_UV, color);
        };

        int count = config.twoDragons ? 2 : 1;
        for (int index = 0; index < count; index++) {
            Vec3d pos = DragonPositions.current(player, index, tickDelta);
            int light = WorldRenderer.getLightmapCoordinates(client.world, BlockPos.ofFloored(pos));

            if (drawFlying) {
                float heading = DragonPositions.orbitAngle(time, index) * MathHelper.DEGREES_PER_RADIAN;
                float look = MathHelper.clamp(MathHelper.wrapDegrees(player.headYaw - heading), -60f, 60f);
                float pitch = MathHelper.clamp(player.getPitch(tickDelta), -40f, 40f);
                DragonModel.Pose pose = new DragonModel.Pose(time, true, false, DragonState.isHappy(),
                        look * MathHelper.RADIANS_PER_DEGREE, pitch * MathHelper.RADIANS_PER_DEGREE);

                matrices.push();
                matrices.translate(pos.x - camera.x, pos.y - camera.y, pos.z - camera.z);
                // во время взлёта плавно разворачивается от направления игрока к направлению полёта
                float yaw = MathHelper.lerpAngleDegrees(flight, player.bodyYaw, heading);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - yaw));
                matrices.scale(-1f, -1f, 1f);
                DragonDraw.draw(matrices, sink, index, pose, light);
                matrices.pop();
            }

            if (drawName) {
                TextRenderer font = client.textRenderer;
                Text name = Text.literal(config.name);
                matrices.push();
                matrices.translate(pos.x - camera.x, pos.y - camera.y + 0.75 * config.size + 0.1 + index * 0.001,
                        pos.z - camera.z);
                matrices.multiply(client.gameRenderer.getCamera().getRotation());
                matrices.scale(0.012f, -0.012f, 0.012f);
                font.draw(name, -font.getWidth(name) / 2f, 0f, 0xFFFFFFFF, false,
                        matrices.peek().getPositionMatrix(), consumers, TextRenderer.TextLayerType.NORMAL,
                        0x50000000, light);
                matrices.pop();
            }
        }
    }
}
