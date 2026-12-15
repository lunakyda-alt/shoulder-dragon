package com.example.shoulderdragon;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.network.ClientPlayerEntity;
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
        String phrase = DragonState.phrase();
        boolean drawName = !config.name.isBlank() && (flight > 0f || !firstPerson);
        CameraHolder.position = context.worldState().cameraRenderState.pos;
        if (phrase != null && !firstPerson) {
            Vec3d at = player.getLerpedPos(tickDelta);
            int light = WorldRenderer.getLightmapCoordinates(client.world, BlockPos.ofFloored(at.x, at.y + 1, at.z));
            label(client, context.matrices(), context.consumers(), phrase, at.x - camera0(context).x,
                    at.y + player.getHeight() + 0.55 - camera0(context).y, at.z - camera0(context).z, 0xC0231619, light);
        }
        if (!drawFlying && !drawName) return;

        Vec3d camera = context.worldState().cameraRenderState.pos;
        MatrixStack matrices = context.matrices();
        VertexConsumerProvider consumers = context.consumers();
        DragonDraw.Sink sink = (stack, layer, geometry) -> geometry.accept(stack.peek(), consumers.getBuffer(layer));

        int count = config.twoDragons ? 2 : 1;
        for (int index = KillEffects.dragonBusy() ? 1 : 0; index < count; index++) {
            Vec3d pos = DragonPositions.current(player, index, tickDelta);
            int light = WorldRenderer.getLightmapCoordinates(client.world, BlockPos.ofFloored(pos));

            if (drawFlying) {
                float heading = DragonPositions.orbitAngle(time, index) * MathHelper.DEGREES_PER_RADIAN;
                float look = MathHelper.clamp(MathHelper.wrapDegrees(player.headYaw - heading), -60f, 60f);
                float pitch = MathHelper.clamp(player.getPitch(tickDelta), -40f, 40f);
                // крылья раскрываются постепенно во время взлёта
                DragonMesh.Pose pose = new DragonMesh.Pose(time, flight, false, DragonState.mood(),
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
                double top = pos.y - camera.y + 0.75 * config.size + 0.1 + index * 0.001;
                if (!config.name.isBlank()) {
                    label(client, matrices, consumers, config.name, pos.x - camera.x, top, pos.z - camera.z,
                            0x50000000, light);
                }
            }
        }
    }

    private static Vec3d camera0(WorldRenderContext context) {
        return context.worldState().cameraRenderState.pos;
    }

    private static void label(MinecraftClient client, MatrixStack matrices, VertexConsumerProvider consumers,
                              String value, double x, double y, double z, int background, int light) {
        TextRenderer font = client.textRenderer;
        Text text = Fonts.bold(value);
        matrices.push();
        matrices.translate(x, y, z);
        matrices.multiply(client.gameRenderer.getCamera().getRotation());
        matrices.scale(0.012f, -0.012f, 0.012f);
        font.draw(text, -font.getWidth(text) / 2f, 0f, 0xFFFFFFFF, false, matrices.peek().getPositionMatrix(),
                consumers, TextRenderer.TextLayerType.NORMAL, background, light);
        matrices.pop();
    }
}
