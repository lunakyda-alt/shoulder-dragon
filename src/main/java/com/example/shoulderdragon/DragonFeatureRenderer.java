package com.example.shoulderdragon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/** Дракончики, сидящие на игроке, и превью в меню. */
public class DragonFeatureRenderer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {

    public DragonFeatureRenderer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        DragonConfig config = DragonConfig.get();
        MinecraftClient client = MinecraftClient.getInstance();
        // только свой дракончик
        if (!config.enabled || client.player == null || state.id != client.player.getId() || state.invisible) return;

        boolean preview = client.currentScreen instanceof DragonScreen;
        boolean flying = config.place == DragonConfig.Place.FLY;
        // летающих и взлетающих рисует FlyingDragonRenderer; здесь полёт нужен только для меню
        if (!preview && DragonState.flight(client.getRenderTickCounter().getTickProgress(false)) > 0f) return;

        DragonDraw.Sink sink = (model, pose, stack, partLight, color) -> queue.submitModel(
                model, pose, stack, model.layer(), partLight, OverlayTexture.DEFAULT_UV, color,
                (Sprite) null, state.outlineColor, null);
        float time = state.age;
        int count = config.twoDragons ? 2 : 1;

        for (int index = 0; index < count; index++) {
            matrices.push();
            float lookYaw = 0;
            float lookPitch = 0;
            // единицы ниже: пиксели модели игрока (1/16 блока)
            if (flying) {
                float angle = time * 0.08f + index * MathHelper.PI;
                matrices.translate(MathHelper.cos(angle) * 14f / 16f,
                        (-4f + MathHelper.sin(time * 0.15f) * 1.5f) / 16f,
                        MathHelper.sin(angle) * 14f / 16f);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - angle * MathHelper.DEGREES_PER_RADIAN));
            } else {
                int side = DragonPositions.side(index);
                float x = side * config.offsetOut;
                float y = -config.offsetUp;
                if (DragonPositions.perch(index) == DragonConfig.Place.HEAD) {
                    getContextModel().head.applyTransform(matrices);
                    y += state.equippedHeadStack.isEmpty() ? -8f : -9f;
                } else {
                    getContextModel().body.applyTransform(matrices);
                    x += side * 6f;
                    y += state.equippedChestStack.isEmpty() ? 0f : -1f;
                    // смотрит туда же, куда и игрок
                    lookYaw = MathHelper.clamp(state.relativeHeadYaw, -60f, 60f) * MathHelper.RADIANS_PER_DEGREE;
                    lookPitch = MathHelper.clamp(state.pitch, -40f, 40f) * MathHelper.RADIANS_PER_DEGREE;
                }
                matrices.translate(x / 16f, y / 16f, -config.offsetForward / 16f);
            }
            DragonModel.Pose pose = new DragonModel.Pose(time, flying, !preview && DragonState.isSleeping(),
                    DragonState.isHappy(), lookYaw, lookPitch);
            DragonDraw.draw(matrices, sink, index, pose, light);
            matrices.pop();
        }
    }
}
